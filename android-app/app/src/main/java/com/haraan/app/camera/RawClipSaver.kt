package com.haraan.app.camera

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

/**
 * THE CLIP AS THE CAMERA RECORDED IT, KEPT.
 *
 * The videos [TrackingVideoSaver] makes have the path, the card and the 3D drawn into the
 * picture and are re-encoded at a lower rate, so the tracker can be neither tested nor trained
 * on them. With this on, the camera's own file is kept beside them, byte for byte, in
 * Movies/[ROOT_ALBUM]/<session>.
 *
 * OFF until the person holding the phone turns it on, and nothing here is ever uploaded: it is
 * their footage, on their phone.
 *
 * Auto segments in which no ball was called are kept too: the balls the tracker MISSED are in
 * there, and those are the ones worth having. Most hold nothing, so only the newest
 * [NO_BALL_KEEP] of them stay.
 */
internal class RawClipSaver private constructor(private val context: Context) {

    data class Status(val saved: Int = 0, val storageFull: Boolean = false)

    private val _status = MutableStateFlow(Status())

    /** Clips kept since the app started, and whether the last one was refused for space. */
    val status: StateFlow<Status> = _status

    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            r.run()
        }, "raw-clip").apply { isDaemon = true }
    }

    private val waiting = File(context.cacheDir, "rawclips")

    init {
        // Copies left when the app was killed mid-save. Runs before any clip of this run is taken.
        runCatching { waiting.deleteRecursively() }
    }

    /**
     * Keeps [file]. With [handOver] the caller is finished with it and it is moved; otherwise it
     * is copied before this returns, so the caller may move or delete it straight after.
     */
    fun keep(
        file: File,
        handOver: Boolean,
        ballCalled: Boolean,
        label: String,
        session: BowlingSessionStore.Session?,
        takenAtMs: Long = System.currentTimeMillis(),
    ) {
        if (context.cacheDir.usableSpace < MIN_FREE_BYTES + file.length()) {
            Log.w(TAG, "raw clip not kept: phone storage nearly full")
            _status.update { it.copy(storageFull = true) }
            if (handOver) runCatching { file.delete() }
            return
        }
        val mine = File(waiting, "${UUID.randomUUID()}.mp4")
        val taken = runCatching {
            mine.parentFile?.mkdirs()
            if (!handOver || !file.renameTo(mine)) {
                file.copyTo(mine, overwrite = true)
                if (handOver) file.delete()
            }
        }.onFailure {
            Log.w(TAG, "raw clip not kept: ${it.message}")
            runCatching { mine.delete() }
            if (handOver) runCatching { file.delete() }
        }.isSuccess
        if (!taken) return

        val name = fileName(if (ballCalled) label else NO_BALL, session?.ball, session?.pitchM, takenAtMs)
        val folder = "$ROOT_ALBUM/${session?.album ?: MATCH_ALBUM}"
        worker.execute {
            try {
                publish(mine, folder, name, takenAtMs)
                _status.update { Status(saved = it.saved + 1) }
                if (!ballCalled) runCatching { dropOldNoBall() }.onFailure { Log.w(TAG, "old no-ball clips not cleared: ${it.message}") }
                Log.i(TAG, "raw clip kept: $folder/$name")
            } catch (t: Throwable) {
                Log.w(TAG, "raw clip not kept: ${t.message}", t)
            } finally {
                runCatching { mine.delete() }
            }
        }
    }

    /**
     * Only the newest [keep] no-ball clips stay, counted from what is on the phone, so a restart
     * does not start the count again. Only ever this app's own clips with the no-ball name.
     */
    internal fun dropOldNoBall(keep: Int = NO_BALL_KEEP) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), ROOT_ALBUM).walkTopDown()
                .filter { it.isFile && it.name.startsWith(NO_BALL_PREFIX) }
                .sortedByDescending { it.lastModified() }.drop(keep).toList()
                .forEach { it.delete() }
            return
        }
        val videos = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val old = ArrayList<Uri>()
        context.contentResolver.query(
            videos,
            arrayOf(MediaStore.Video.Media._ID),
            "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Video.Media.DISPLAY_NAME} LIKE ? AND ${MediaStore.Video.Media.OWNER_PACKAGE_NAME} = ?",
            arrayOf("${Environment.DIRECTORY_MOVIES}/$ROOT_ALBUM/%", "$NO_BALL_PREFIX%", context.packageName),
            "${MediaStore.Video.Media._ID} DESC",
        )?.use { c ->
            while (c.moveToNext()) if (c.position >= keep) old += ContentUris.withAppendedId(videos, c.getLong(0))
        }
        old.forEach { context.contentResolver.delete(it, null, null) }
    }

    /** Puts [file] in the Gallery. */
    private fun publish(file: File, folder: String, name: String, takenAtMs: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // As in TrackingVideoSaver: no storage permission is asked for on old phones.
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), folder).apply { mkdirs() }
            file.copyTo(File(dir, name), overwrite = true)
            return
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$folder/")
            put(MediaStore.Video.Media.DATE_TAKEN, takenAtMs)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri: Uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: error("the Gallery refused a new video")
        try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: error("the Gallery gave no place to write")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    companion object {
        private const val TAG = "RawClipSaver"

        /** Under Movies, beside the drawn videos' albums and never mixed into them. */
        const val ROOT_ALBUM = "Haraan Raw Clips"
        const val MATCH_ALBUM = "Match camera"
        const val NO_BALL = "No ball called"
        private const val NO_BALL_PREFIX = "Raw $NO_BALL"

        /** About ten minutes of Auto segments. */
        const val NO_BALL_KEEP = 60

        /** Left free for the match itself: its clips and replays need room too. */
        private const val MIN_FREE_BYTES = 1024L * 1024 * 1024

        private const val PREFS = "raw_clips"
        private const val KEY = "keep"

        fun isOn(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

        fun setOn(context: Context, on: Boolean) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()

        /**
         * "Raw Ball 3 tennis 16.5m 2026-12-24 18-04-11.mp4". The ball and the pitch length are in
         * the name because a speed cannot be worked out from the clip without them. A session with
         * no length set is a full pitch; a match clip carries neither.
         */
        fun fileName(label: String, ball: String?, pitchM: Double?, takenAtMs: Long): String {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH-mm-ss", Locale.US).format(Date(takenAtMs))
            val pitch = if (ball == null) null else "%.1fm".format(Locale.US, pitchM ?: FULL_PITCH_M)
            return listOfNotNull("Raw", label.ifBlank { "Ball" }, ball, pitch)
                .joinToString(" ")
                .replace(Regex("[^A-Za-z0-9. -]"), "")
                .replace(Regex("\\s+"), " ")
                .trim() + " $stamp.mp4"
        }

        private const val FULL_PITCH_M = 20.12

        @Volatile private var instance: RawClipSaver? = null
        fun get(context: Context): RawClipSaver =
            instance ?: synchronized(this) {
                instance ?: RawClipSaver(context.applicationContext).also { instance = it }
            }
    }
}
