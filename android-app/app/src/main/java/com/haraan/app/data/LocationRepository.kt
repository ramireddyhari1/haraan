package com.haraan.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Location outcomes. Success is a single [Resolved] state; failures are split so the
 * UI can say what actually went wrong instead of a blanket "Denied".
 */
sealed class LocationState {
    object Idle : LocationState()
    object Locating : LocationState()
    /** Permission was refused — prompt the user to grant it. */
    object Denied : LocationState()
    /**
     * The device's own location switch is OFF. Distinct from [Unavailable] because the
     * fix is different: no amount of retrying helps until the user turns it on, and an
     * app that says "couldn't get a fix" while the master switch is off is sending
     * people to look for a problem that isn't theirs to find.
     */
    object ServicesOff : LocationState()

    /** Permission is granted, services are on, but no fix could be obtained. */
    object Unavailable : LocationState()
    data class Resolved(
        val city: String,
        val district: String = "",
        val area: String = "",
        val plusCode: String = "",
        val latitude: Double? = null,
        val longitude: Double? = null,
    ) : LocationState()
}

data class CityOption(val name: String, val district: String = "")

class LocationRepository(private val context: Context) {

    private companion object {
        /**
         * Every await here is time-boxed, because none of these APIs promise to come
         * back. `getCurrentLocation` waits for a fix that may never arrive indoors, and
         * `Geocoder`'s listener can simply never fire — on an emulator both answer
         * instantly from a mock provider, which is why this only ever bites real users.
         * A wrong answer fast beats a spinner that never resolves.
         */
        /** The whole fix, wi-fi/cell and GPS asked at once, may take at most this long. */
        const val FIX_BUDGET_MS = 8_000L

        /** Naming the fix (platform geocoder, then Google) may take at most this long in all. */
        const val NAME_BUDGET_MS = 4_000L
        const val GEOCODE_MS = 2_500L

        /**
         * One reading at a time for the whole app. Create Match starts one as it opens and
         * the location field can ask again before it lands; both now share the same answer
         * instead of each waking the GPS.
         */
        private val lock = Any()
        private var inFlight: kotlinx.coroutines.Deferred<LocationState>? = null
        private val readScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)
        private val _reading = kotlinx.coroutines.flow.MutableStateFlow(false)

        /**
         * A fix this tight names the right village. Coarser ones (a cell tower, or the
         * ~2 km grid Android hands out under "Approximate location") routinely land in
         * the NEXT town — Vaddeswaram reading as Tadepalle — so they trigger a GPS try.
         */
        const val GOOD_ACCURACY_M = 300f

        /** A last-known fix older than this is where the phone WAS, not where it is. */
        const val MAX_FIX_AGE_MS = 2 * 60_000L

        const val SOURCE_GPS = "gps"
        const val SOURCE_MANUAL = "manual"
    }

    private val prefs = context.getSharedPreferences("location_prefs", Context.MODE_PRIVATE)

    init {
        // Make the cached city list available synchronously for the picker.
        CityCatalog.warm(context)
    }

    /** True while a location reading is under way anywhere in the app. */
    val reading: kotlinx.coroutines.flow.StateFlow<Boolean> get() = _reading

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun cached(): LocationState? {
        val city = prefs.getString("city", null) ?: return null
        return LocationState.Resolved(
            city = city,
            district = prefs.getString("district", "") ?: "",
            area = prefs.getString("area", "") ?: "",
            plusCode = prefs.getString("plusCode", "") ?: "",
            latitude = prefs.getString("lat", null)?.toDoubleOrNull(),
            longitude = prefs.getString("lng", null)?.toDoubleOrNull(),
        )
    }

    /** Has the user granted PRECISE location (not just Android 12+'s "Approximate")? */
    fun hasPrecisePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Should the app silently re-detect on open? Yes when the saved place came from GPS
     * (it goes stale the moment the user moves), no when they picked a city by hand —
     * someone browsing Bengaluru from Vijayawada must not be yanked back home. Installs
     * from before `source` existed: a GPS detection always saved an area, a manual pick
     * never did, so the area tells them apart.
     */
    fun shouldAutoRefresh(): Boolean {
        if (!hasPermission()) return false
        return when (prefs.getString("source", null)) {
            SOURCE_MANUAL -> false
            SOURCE_GPS -> true
            else -> prefs.getString("city", null) == null || !prefs.getString("area", "").isNullOrBlank()
        }
    }

    /** The saved place was chosen in the picker rather than read from GPS. */
    fun pickedByHand(): Boolean = prefs.getString("source", null) == SOURCE_MANUAL

    fun recents(): List<CityOption> {
        val raw = prefs.getString("recents", "") ?: return emptyList()
        return raw.split("|").filter { it.isNotBlank() }.map { CityOption(it) }
    }

    /** Full catalog + popular subset for the picker (from the shared cities.json). */
    fun allCities(): List<CityOption> = CityCatalog.all()
    fun popularCities(): List<CityOption> = CityCatalog.popular()

    /** Refresh the city catalog from the server (call once when the app opens). */
    suspend fun refreshCatalog() = CityCatalog.refresh(context)

    /**
     * Instant city selection with no coordinates — used to update the UI the moment
     * the user taps a city, before the (async) geocode returns. Distance features
     * stay in city-string mode until [selectCity] upgrades this with real coords.
     */
    fun selectCityQuick(option: CityOption): LocationState {
        prefs.edit()
            .putString("city", option.name)
            .putString("district", option.district)
            .putString("area", "")     // a manually picked city has no precise area
            .putString("plusCode", "") // …nor a precise Plus Code
            .remove("lat")
            .remove("lng")
            .putString("source", SOURCE_MANUAL)
            .apply()
        addRecent(option.name)
        return LocationState.Resolved(option.name, option.district)
    }

    /**
     * Select a city and pin it to real coordinates via the Google Geocoding API
     * (the same key that powers the venue map). Those coords let events sort by true
     * km distance and the GameHub 30 km venue filter work off a chosen city, not just
     * a GPS fix. Falls back to the coordinate-less selection when geocoding fails.
     */
    suspend fun selectCity(option: CityOption): LocationState {
        val quick = selectCityQuick(option)
        val query = listOf(option.name, option.district, "India")
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
        val coords = com.haraan.app.ui.util.VenueMap.geocode(query) ?: return quick

        val plusCode = PlusCode.localCode(coords.first, coords.second)
        prefs.edit()
            .putString("plusCode", plusCode)
            .putString("lat", coords.first.toString())
            .putString("lng", coords.second.toString())
            .apply()
        return LocationState.Resolved(
            city = option.name,
            district = option.district,
            plusCode = plusCode,
            latitude = coords.first,
            longitude = coords.second,
        )
    }

    /**
     * Select a Google Places search result — an area, village or neighbourhood the city
     * catalog doesn't list. The place's own name becomes the area and its town (mapped
     * through the catalog's aliases) the city, pinned to the place's exact coordinates.
     * Saved as a manual pick so opening the app doesn't snap back to GPS. Null when the
     * place can't be resolved, so the caller can keep the sheet open.
     */
    suspend fun selectPlace(
        suggestion: com.haraan.app.ui.util.VenueMap.PlaceSuggestion,
        sessionToken: String,
    ): LocationState? {
        val place = com.haraan.app.ui.util.VenueMap.placeDetails(suggestion.placeId, sessionToken)
            ?: return null
        val city = CityCatalog.normalize(place.city).ifBlank { place.name }
        val area = place.name.takeUnless { it.equals(city, ignoreCase = true) }.orEmpty()
        val plusCode = PlusCode.localCode(place.lat, place.lng)
        prefs.edit()
            .putString("city", city)
            .putString("district", place.district)
            .putString("area", area)
            .putString("plusCode", plusCode)
            .putString("lat", place.lat.toString())
            .putString("lng", place.lng.toString())
            .putString("source", SOURCE_MANUAL)
            .apply()
        addRecent(city)
        return LocationState.Resolved(
            city = city,
            district = place.district,
            area = area,
            plusCode = plusCode,
            latitude = place.lat,
            longitude = place.lng,
        )
    }

    /**
     * [save] = false reads where the phone is without making it the app's location —
     * for a match's own pin, which must not overwrite a city the user picked by hand.
     */
    suspend fun detectCurrent(save: Boolean = true): LocationState {
        if (!hasPermission()) return LocationState.Denied
        // Ask BEFORE burning twelve seconds on a fix that cannot arrive.
        if (!servicesEnabled()) return LocationState.ServicesOff

        // Join a reading already under way rather than starting a second one.
        val reading = synchronized(lock) {
            inFlight?.takeIf { it.isActive } ?: readScope.async { readHere() }.also { mine ->
                inFlight = mine
                _reading.value = true
                mine.invokeOnCompletion {
                    synchronized(lock) {
                        if (inFlight === mine) {
                            inFlight = null
                            _reading.value = false
                        }
                    }
                }
            }
        }
        val state = runCatching { reading.await() }.getOrElse {
            if (it is kotlinx.coroutines.CancellationException) throw it
            LocationState.Unavailable
        }
        if (save) save(state)
        return state
    }

    private fun save(state: LocationState) {
        val r = state as? LocationState.Resolved ?: return
        val lat = r.latitude ?: return
        val lng = r.longitude ?: return
        prefs.edit()
            .putString("city", r.city)
            .putString("district", r.district)
            .putString("area", r.area)
            .putString("plusCode", r.plusCode)
            .putString("lat", lat.toString())
            .putString("lng", lng.toString())
            .putString("source", SOURCE_GPS)
            .apply()
        addRecent(r.city)
    }

    /** One reading: the fix, then its name. Never saves; [detectCurrent] decides that. */
    private suspend fun readHere(): LocationState {
        val loc = currentFix() ?: return LocationState.Unavailable

        // Name the coordinates. The platform geocoder first (free, offline-capable on
        // devices that ship a backend), then the web API, and only "Unknown" if both
        // fail — a real fix labelled "Unknown" reads to the user as no fix at all.
        // The whole naming step is time-boxed: the fix is what matters, the name is a label.
        var rawCity = ""
        var district = ""
        var area = ""
        withTimeoutOrNull(NAME_BUDGET_MS) {
            val address = withTimeoutOrNull(GEOCODE_MS) { geocode(loc.latitude, loc.longitude) }
            rawCity = address?.locality ?: address?.subAdminArea ?: ""
            district = address?.subAdminArea ?: ""
            // featureName is often a Google plus code ("92VG+VVG") — never a place name a person
            // would say, so skip anything that has a '+' in it.
            area = listOfNotNull(address?.subLocality, address?.thoroughfare, address?.featureName)
                .firstOrNull { it.isNotBlank() && '+' !in it && !it.equals(rawCity, ignoreCase = true) }
                ?: ""

            if (rawCity.isBlank()) {
                val web = com.haraan.app.ui.util.VenueMap.reverseGeocode(loc.latitude, loc.longitude)
                if (web != null) {
                    rawCity = web.city.ifBlank { web.district }
                    if (district.isBlank()) district = web.district
                    if (area.isBlank() && '+' !in web.area && !web.area.equals(rawCity, ignoreCase = true)) area = web.area
                }
            }
        }

        // Normalise to the catalog spelling so it matches how events store their city.
        val city = CityCatalog.normalize(rawCity).ifBlank { "Unknown" }
        val plusCode = PlusCode.localCode(loc.latitude, loc.longitude)

        return LocationState.Resolved(city, district, area, plusCode, loc.latitude, loc.longitude)
    }

    /**
     * Is the device's own location switch on? Nothing below works while it is off, and
     * `getCurrentLocation` does not fail fast in that state — it simply never answers.
     */
    private fun servicesEnabled(): Boolean = try {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            manager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) ||
                manager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)
        }
    } catch (e: Exception) {
        // Can't tell — assume on and let the fix attempt be the judge, rather than
        // blocking a user whose device just answers this question oddly.
        true
    }

    /**
     * Get a location fix, escalating and time-boxed at every step:
     *
     *  1. a quick balanced fix (wi-fi / cell — usually instant outdoors AND indoors),
     *  2. the fused last-known (free and immediate when there is one),
     *  3. a real GPS attempt, which is the slow one and so goes third, not first,
     *  4. the platform LocationManager, for handsets where Play services is missing
     *     or crippled — common on the budget devices this app is actually used on.
     *
     * The previous version awaited step 1 with NO timeout, so a phone that could not
     * produce a balanced fix never reached steps 2-4 and the UI sat on "Reading GPS…"
     * forever.
     *
     * "City-level is enough" turned out to be wrong for villages a few km apart: a
     * balanced fix is often a cell tower in the neighbouring town, and the last-known
     * fix was taken at ANY age — so someone home in Vaddeswaram read "Tadepalle". Now
     * a fix is only taken as-is when it is tight ([GOOD_ACCURACY_M]); otherwise GPS
     * gets a turn, and among the leftovers the freshest, most accurate one wins, with
     * stale last-knowns used only when there is nothing else at all.
     */
    @Suppress("MissingPermission")
    private suspend fun currentFix(): Location? = kotlinx.coroutines.coroutineScope {
        // A tight fix from the last two minutes is where the phone is now: use it at once.
        val last = withTimeoutOrNull(1_500L) { fusedLast() }
        if (last != null && last.isTight()) return@coroutineScope last

        // Wi-fi/cell and GPS asked at the SAME time (they used to wait for each other,
        // up to 6 s + 12 s). The first tight answer wins; otherwise the best we have
        // when both are done or the budget runs out.
        val got = java.util.concurrent.CopyOnWriteArrayList<Location>()
        val tight = kotlinx.coroutines.CompletableDeferred<Location?>()
        // HIGH_ACCURACY needs FINE; under "Approximate" Android still answers, coarsely.
        val asks = listOf(Priority.PRIORITY_BALANCED_POWER_ACCURACY, Priority.PRIORITY_HIGH_ACCURACY).map { priority ->
            launch {
                val fix = fusedCurrent(priority) ?: return@launch
                got += fix
                if (fix.isTight()) tight.complete(fix)
            }
        }
        val allDone = launch { asks.forEach { it.join() }; tight.complete(null) }
        val winner = withTimeoutOrNull(FIX_BUDGET_MS) { tight.await() }
        asks.forEach { it.cancel() }
        allDone.cancel()
        if (winner != null) return@coroutineScope winner

        val candidates = got.toList() + listOfNotNull(last, legacyLast())
        candidates.filter { it.isFresh() }.minByOrNull { it.accuracyOrWorst() }
            ?: candidates.maxByOrNull { it.elapsedRealtimeNanos }
    }

    private fun Location.accuracyOrWorst(): Float = if (hasAccuracy()) accuracy else Float.MAX_VALUE
    private fun Location.isTight(): Boolean = hasAccuracy() && accuracy <= GOOD_ACCURACY_M && isFresh()
    private fun Location.isFresh(): Boolean =
        (android.os.SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000 <= MAX_FIX_AGE_MS

    @Suppress("MissingPermission")
    private suspend fun fusedCurrent(priority: Int): Location? = suspendCancellableCoroutine { cont ->
        try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val cts = CancellationTokenSource()
            client.getCurrentLocation(priority, cts.token)
                .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            // Also cancels on TIMEOUT, so an abandoned request stops holding the radio.
            cont.invokeOnCancellation { cts.cancel() }
        } catch (e: Exception) {
            if (cont.isActive) cont.resume(null)
        }
    }

    @Suppress("MissingPermission")
    private suspend fun fusedLast(): Location? = suspendCancellableCoroutine { cont ->
        try {
            LocationServices.getFusedLocationProviderClient(context).lastLocation
                .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        } catch (e: Exception) {
            if (cont.isActive) cont.resume(null)
        }
    }

    @Suppress("MissingPermission")
    private fun legacyLast(): Location? = try {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        manager.getProviders(true)
            .mapNotNull { manager.getLastKnownLocation(it) }
            .maxByOrNull { it.time }
    } catch (e: Exception) {
        null
    }

    /**
     * Reverse-geocode a fix with the PLATFORM geocoder; async API on Android 13+, sync
     * (deprecated) below. Returns null on any failure — the caller then falls back to
     * the web API. Guarded on [Geocoder.isPresent], which is false on handsets that
     * ship no geocoder backend at all and where this would otherwise always throw.
     */
    private suspend fun geocode(lat: Double, lng: Double): Address? = try {
        if (!Geocoder.isPresent()) {
            null
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                Geocoder(context).getFromLocation(lat, lng, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (cont.isActive) cont.resume(addresses.firstOrNull())
                    }

                    override fun onError(errorMessage: String?) {
                        if (cont.isActive) cont.resume(null)
                    }
                })
            }
        } else {
            // Blocking network I/O: never on the caller's (often the UI) thread.
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                Geocoder(context).getFromLocation(lat, lng, 1)?.firstOrNull()
            }
        }
    } catch (e: Exception) {
        null
    }

    private fun addRecent(city: String) {
        if (city.isBlank() || city == "Unknown") return
        val current = recents().map { it.name }.toMutableList()
        current.remove(city)
        current.add(0, city)
        prefs.edit().putString("recents", current.take(5).joinToString("|")).apply()
    }
}
