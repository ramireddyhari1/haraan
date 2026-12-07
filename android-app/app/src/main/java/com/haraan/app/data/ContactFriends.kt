package com.haraan.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Which of the viewer's phone contacts play on Haraan, as player id → the name THEY saved.
 *
 * Opt-in only (READ_CONTACTS, asked from the ActionBoard card that explains why). The phone
 * book is read here, each number reduced to its last 10 digits and SHA-256 hashed, and only
 * the hashes go to POST /api/players/contacts/match — which stores nothing. The matched PLAYER
 * IDS (only — never numbers, hashes or the names saved in the phone book) are then kept on the
 * account (PUT /api/players/contacts/players), so every phone the player signs in on shows the
 * same contacts; a phone without the permission shows them under their Haraan names.
 */
object ContactFriends {
  private const val PREFS = "contact_friends"
  private const val KEY_MAP = "names"
  private const val KEY_SYNCED_AT = "synced_at"
  private const val KEY_DISMISSED = "dismissed"
  private const val KEY_ACCOUNT_MAP = "account_names"
  private const val KEY_ACCOUNT_AT = "account_synced_at"
  private const val KEY_ACCOUNT_UPLOADED = "account_uploaded"
  private const val PAGE = 3000
  private const val RESYNC_MS = 24L * 60 * 60 * 1000

  private val _names = MutableStateFlow<Map<String, String>>(emptyMap())
  /** player id → contact display name. Empty until the user opts in and a sync lands. */
  val names: StateFlow<Map<String, String>> = _names.asStateFlow()

  fun hasPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

  /**
   * Should this account see the contacts ask? One answer per ACCOUNT, ever: the answer is
   * kept on the server, so an app update, reinstall or new phone never asks again. A local
   * per-account mark skips the network after the first check. Unreachable server = don't ask
   * now (try next time) rather than risk asking twice.
   */
  suspend fun shouldAsk(context: Context, token: String?): Boolean {
    if (token.isNullOrBlank() || hasPermission(context)) return false
    val key = answeredKey(token) ?: return false
    if (prefs(context).getBoolean(key, false)) return false
    // "Not now" on an older build (one mark for the whole phone): count it, don't re-ask.
    if (prefs(context).getBoolean(KEY_DISMISSED, false)) {
      markAnswered(context, token)
      return false
    }
    val asked = withContext(Dispatchers.IO) { runCatching { serverAsked(token) }.getOrNull() } ?: return false
    if (asked) prefs(context).edit().putBoolean(key, true).apply()
    return !asked
  }

  /** The player answered (Allow or Not now), or already has it on: remember it for the account. */
  suspend fun markAnswered(context: Context, token: String?) {
    if (token.isNullOrBlank()) return
    val key = answeredKey(token) ?: return
    if (prefs(context).getBoolean(key, false)) return
    val saved = withContext(Dispatchers.IO) { runCatching { serverMarkAsked(token) }.getOrDefault(false) }
    // Only cached once the server has it — otherwise the next open sends it again.
    if (saved) prefs(context).edit().putBoolean(key, true).apply()
  }

  /** "answered:<user id from the JWT>" — so a second account on this phone is still asked once. */
  private fun answeredKey(token: String): String? = accountKey(token, KEY_DISMISSED)

  /** "<prefix>:<user id from the JWT>" — prefs that belong to one account, not the phone. */
  private fun accountKey(token: String?, prefix: String): String? = runCatching {
    val payload = token?.split(".")?.getOrNull(1) ?: return null
    val json = JSONObject(String(android.util.Base64.decode(payload, android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.NO_WRAP)))
    json.optString("sub").takeIf { it.isNotBlank() }?.let { "$prefix:$it" }
  }.getOrNull()

  /** The account's saved contact players: player id → Haraan name. Null if unreachable. */
  private fun getAccountPlayers(token: String): Map<String, String>? {
    val conn = (URL("${ApiConfig.BASE_URL.trimEnd('/')}/api/players/contacts/players").openConnection() as HttpURLConnection).apply {
      connectTimeout = 10_000; readTimeout = 15_000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    return try {
      if (conn.responseCode !in 200..299) return null
      val arr = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("data") ?: return emptyMap()
      (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val p = o.optString("playerId"); val n = o.optString("name")
        if (p.isBlank()) null else p to n
      }.toMap()
    } finally { conn.disconnect() }
  }

  private fun putAccountPlayers(token: String, playerIds: List<String>): Boolean {
    val conn = (URL("${ApiConfig.BASE_URL.trimEnd('/')}/api/players/contacts/players").openConnection() as HttpURLConnection).apply {
      requestMethod = "PUT"; doOutput = true
      connectTimeout = 10_000; readTimeout = 15_000
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    return try {
      conn.outputStream.use { it.write(JSONObject().put("player_ids", JSONArray(playerIds)).toString().toByteArray()) }
      conn.responseCode in 200..299
    } finally { conn.disconnect() }
  }

  private fun serverAsked(token: String): Boolean? {
    val conn = (URL("${ApiConfig.BASE_URL.trimEnd('/')}/api/players/contacts/asked").openConnection() as HttpURLConnection).apply {
      connectTimeout = 10_000; readTimeout = 10_000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    return try {
      if (conn.responseCode !in 200..299) null
      else JSONObject(conn.inputStream.bufferedReader().readText()).optBoolean("asked", false)
    } finally { conn.disconnect() }
  }

  private fun serverMarkAsked(token: String): Boolean {
    val conn = (URL("${ApiConfig.BASE_URL.trimEnd('/')}/api/players/contacts/asked").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"; doOutput = true
      connectTimeout = 10_000; readTimeout = 10_000
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    return try {
      conn.outputStream.use { it.write("{}".toByteArray()) }
      conn.responseCode in 200..299
    } finally { conn.disconnect() }
  }

  /**
   * Loads the last answer from disk so cards can show contacts before any network call.
   * With contacts allowed on this phone: the names from this phone book. Without (a new
   * phone, or never allowed here): the account's saved contact players, under their Haraan
   * names — the same list on every phone the player signs in on.
   */
  fun load(context: Context) {
    val raw = if (hasPermission(context)) prefs(context).getString(KEY_MAP, null)
    else accountKey(TokenStore.getSignedInToken(context), KEY_ACCOUNT_MAP)?.let { prefs(context).getString(it, null) }
    if (raw == null) { _names.value = emptyMap(); return }
    _names.value = parseMap(raw)
  }

  private fun parseMap(raw: String): Map<String, String> = runCatching {
    val o = JSONObject(raw)
    o.keys().asSequence().associateWith { o.optString(it) }
  }.getOrDefault(emptyMap())

  /** No contacts permission on this phone: fetch the account's saved list (at most daily). */
  private suspend fun syncFromAccount(context: Context, token: String, force: Boolean) {
    val mapKey = accountKey(token, KEY_ACCOUNT_MAP) ?: return
    val atKey = accountKey(token, KEY_ACCOUNT_AT) ?: return
    val last = prefs(context).getLong(atKey, 0L)
    if (!force && System.currentTimeMillis() - last < RESYNC_MS && prefs(context).contains(mapKey)) return
    val list = withContext(Dispatchers.IO) { runCatching { getAccountPlayers(token) }.getOrNull() } ?: return
    prefs(context).edit()
      .putString(mapKey, JSONObject(list as Map<*, *>).toString())
      .putLong(atKey, System.currentTimeMillis())
      .apply()
    _names.value = list
  }

  /**
   * Re-matches the phone book when permission is held and the last sync is over a day old
   * (or [force]). Quiet on failure — the cards simply keep the last answer.
   */
  suspend fun syncIfDue(context: Context, token: String?, force: Boolean = false) {
    if (token.isNullOrBlank()) return
    if (!hasPermission(context)) { syncFromAccount(context, token, force); return }
    val last = prefs(context).getLong(KEY_SYNCED_AT, 0L)
    // An account whose list was never saved on the server (matched on an older build) gets
    // one match now, so its other phones see the same contacts.
    val uploadedKey = accountKey(token, KEY_ACCOUNT_UPLOADED)
    val uploaded = uploadedKey == null || prefs(context).getBoolean(uploadedKey, false)
    if (!force && uploaded && System.currentTimeMillis() - last < RESYNC_MS && _names.value.isNotEmpty()) return
    withContext(Dispatchers.IO) {
      runCatching {
        val book = readContacts(context)              // hash → contact name
        if (book.isEmpty()) return@runCatching
        val found = HashMap<String, String>()
        book.keys.chunked(PAGE).forEach { page ->
          for ((hash, playerId) in postHashes(token, page)) {
            book[hash]?.let { found[playerId] = it }
          }
        }
        prefs(context).edit()
          .putString(KEY_MAP, JSONObject(found as Map<*, *>).toString())
          .putLong(KEY_SYNCED_AT, System.currentTimeMillis())
          .apply()
        _names.value = found
        // Keep the account's list on the server: player ids ONLY — no numbers, no hashes,
        // never the names saved in this phone book.
        val saved = runCatching { putAccountPlayers(token, found.keys.toList()) }.getOrDefault(false)
        if (saved && uploadedKey != null) prefs(context).edit().putBoolean(uploadedKey, true).apply()
      }
    }
  }

  /** The comparable form of a number: its last 10 digits, matching the server's phoneKey. */
  internal fun phoneKey(raw: String): String? {
    val digits = raw.filter { it.isDigit() }
    return if (digits.length >= 10) digits.takeLast(10) else null
  }

  private fun sha256(s: String): String =
    MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

  private fun readContacts(context: Context): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    val cursor = context.contentResolver.query(
      ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
      arrayOf(
        ContactsContract.CommonDataKinds.Phone.NUMBER,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
      ),
      null, null, null,
    ) ?: return out
    cursor.use { c ->
      while (c.moveToNext()) {
        val key = phoneKey(c.getString(0).orEmpty()) ?: continue
        val name = c.getString(1)?.trim().orEmpty()
        if (name.isNotEmpty()) out.putIfAbsent(sha256(key), name)
      }
    }
    return out
  }

  /** hash → player id for the hashes that belong to players. */
  private fun postHashes(token: String, hashes: List<String>): List<Pair<String, String>> {
    val conn = (URL("${ApiConfig.BASE_URL.trimEnd('/')}/api/players/contacts/match").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      connectTimeout = 15_000
      readTimeout = 20_000
      doOutput = true
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    try {
      conn.outputStream.use { it.write(JSONObject().put("hashes", JSONArray(hashes)).toString().toByteArray()) }
      if (conn.responseCode !in 200..299) return emptyList()
      val arr = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("data") ?: return emptyList()
      return (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val h = o.optString("hash"); val p = o.optString("playerId")
        if (h.isBlank() || p.isBlank()) null else h to p
      }
    } finally {
      conn.disconnect()
    }
  }

  private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
