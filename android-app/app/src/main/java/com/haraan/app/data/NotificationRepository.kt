package com.haraan.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/** One notification in the bell inbox (GET /api/notifications). */
data class NotificationItem(
  val id: Long,
  val title: String,
  val body: String,
  val imageUrl: String?,
  val deepLink: String?,
  val read: Boolean,
  val createdAt: String?,
  /**
   * What produced this notice: "rewards", "composer", or null for the rest (join
   * requests, squad news). The inbox styles each kind differently; older servers
   * don't send it, so every reader must cope with null.
   */
  val source: String? = null,
  /** The player behind a player alert (follow / congrats / like / comment), e.g. "HRN00210". */
  val actorId: String? = null,
  /** Whether you already follow [actorId]; null when the notice isn't about a player. */
  val following: Boolean? = null,
  /** The medals a reward notice names (tier + icon key for the badge artwork). */
  val badges: List<NotificationBadge> = emptyList(),
  /** The join request this notice is about; null for other notices and on older servers. */
  val join: JoinNotice? = null,
)

/**
 * Where a join request stands: "pending", "accepted" (into [team]), "declined", "cancelled"
 * (the player withdrew), "ended" (match over) or "closed" (the match never happened).
 */
data class JoinNotice(val requestId: String?, val state: String, val team: String?, val avatar: String?) {
  val open: Boolean get() = state == "pending" && requestId != null
}

/** One badge in a reward notice: drawn with the same medal artwork as the profile. */
data class NotificationBadge(val name: String, val tier: String, val icon: String)

/** The bell inbox: the delivered notifications for this user + the unread count. */
data class NotificationInbox(
  val unread: Int,
  val items: List<NotificationItem>,
)

/**
 * The app's bell inbox, backed by /api/notifications. The admin/Haraan team
 * composes messages in the Filament control panel; open apps refetch live via
 * the Reverb `notifications` signal. Mirrors [SupportRepository]'s HTTP shape.
 */
class NotificationRepository(
  private val baseUrl: String = ApiConfig.BASE_URL,
) {
  /** The user's inbox, newest first. Empty inbox on any failure (honest empty state). */
  suspend fun getInbox(token: String): NotificationInbox = withContext(Dispatchers.IO) {
    val root = JSONObject(request("/api/notifications", "GET", token, null))
    val arr = root.optJSONArray("notifications")
    val items = buildList {
      if (arr != null) {
        for (i in 0 until arr.length()) {
          val o = arr.getJSONObject(i)
          add(
            NotificationItem(
              id = o.optLong("id", 0L),
              title = o.optString("title", ""),
              body = o.optString("body", ""),
              imageUrl = o.optString("image_url", null).takeIf { !it.isNullOrBlank() && it != "null" },
              deepLink = o.optString("deep_link", null).takeIf { !it.isNullOrBlank() && it != "null" },
              read = o.optBoolean("read", false),
              createdAt = o.optString("created_at", null).takeIf { !it.isNullOrBlank() && it != "null" },
              source = o.optString("source", null).takeIf { !it.isNullOrBlank() && it != "null" },
              actorId = o.optString("actor_id", null).takeIf { !it.isNullOrBlank() && it != "null" },
              following = if (o.has("following") && !o.isNull("following")) o.optBoolean("following") else null,
              badges = o.optJSONArray("badges")?.let { b ->
                (0 until b.length()).mapNotNull { k ->
                  b.optJSONObject(k)?.let { x -> NotificationBadge(x.optString("name"), x.optString("tier", "bronze"), x.optString("icon", "")) }
                }
              }.orEmpty(),
              join = o.optJSONObject("join")?.let { j ->
                fun text(key: String) = if (j.isNull(key)) null else j.optString(key).takeIf { it.isNotBlank() }
                JoinNotice(text("id"), text("state") ?: "closed", text("team"), text("avatar"))
              },
            )
          )
        }
      }
    }
    NotificationInbox(unread = root.optInt("unread", 0), items = items)
  }

  /** Mark one notification read, or all of them when [id] is null. */
  suspend fun markRead(token: String, id: Long? = null): Boolean = withContext(Dispatchers.IO) {
    val payload = JSONObject().apply { if (id != null) put("id", id) }.toString()
    runCatching { request("/api/notifications/read", "POST", token, payload) }.isSuccess
  }

  /** Register this device's FCM token (Phase 2 delivery). Best-effort. */
  suspend fun registerDevice(token: String, fcmToken: String): Boolean = withContext(Dispatchers.IO) {
    val payload = JSONObject().put("token", fcmToken).put("platform", "android").toString()
    runCatching { request("/api/devices/register", "POST", token, payload) }.isSuccess
  }

  private fun request(path: String, method: String, token: String, jsonBody: String?): String {
    val connection = (URL("${baseUrl.trimEnd('/')}$path").openConnection() as HttpURLConnection).apply {
      requestMethod = method
      connectTimeout = 15000
      readTimeout = 15000
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
      if (jsonBody != null) {
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
      }
    }
    try {
      if (jsonBody != null) {
        connection.outputStream.use { it.write(jsonBody.toByteArray()) }
      }
      val code = connection.responseCode
      val stream = if (code >= 400) connection.errorStream else connection.inputStream
      val text = stream?.let { BufferedReader(InputStreamReader(it)).use { r -> r.readText() } } ?: ""
      if (code !in 200..299) {
        throw IllegalStateException("Request failed ($code)")
      }
      return text
    } finally {
      connection.disconnect()
    }
  }
}
