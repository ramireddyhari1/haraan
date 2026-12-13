package com.haraan.app.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * An account this phone can return to with one tap ("Continue as Hari") after signing out —
 * the Zomato / iPhone style sign-in screen.
 *
 * [quickToken] is NOT a session. It is a single-use key the server trades for a fresh session,
 * and only from this same app install; "sign out everywhere", a password change or suspension
 * kills it server-side (see QuickLoginController). [sessionHash] is the SHA-256 of the session
 * it was minted under, so a new sign-in knows to mint again.
 *
 * Kept apart from [AccountStore]: that roster is "signed in now", this one is "may come back".
 * Signing out removes an account from the roster but keeps it here.
 */
data class RememberedAccount(
  val playerId: String,
  val name: String,
  val username: String?,
  val avatar: String?,
  val quickToken: String,
  val sessionHash: String,
  val lastUsedAt: Long,
) {
  val handleOrId: String get() = username?.let { "@$it" } ?: playerId
}

object RememberedAccounts {
  private const val PREFS_FILE = "haraan_secure_prefs"
  private const val KEY = "key_remembered_accounts"
  const val MAX = 5

  private fun prefs(context: Context) = EncryptedSharedPreferences.create(
    PREFS_FILE,
    MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
    context.applicationContext,
    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
  )

  /** Most recently used first. */
  fun all(context: Context): List<RememberedAccount> = try {
    val raw = prefs(context).getString(KEY, null)
    if (raw.isNullOrBlank()) emptyList() else parse(raw).sortedByDescending { it.lastUsedAt }
  } catch (_: Exception) {
    emptyList()
  }

  fun find(context: Context, playerId: String): RememberedAccount? = all(context).firstOrNull { it.playerId == playerId }

  fun hashOf(session: String): String =
    MessageDigest.getInstance("SHA-256").digest(session.toByteArray()).joinToString("") { "%02x".format(it) }

  /** True when this session already has a key on file — nothing to mint. */
  fun hasKeyFor(context: Context, session: String): Boolean {
    val h = hashOf(session)
    return all(context).any { it.sessionHash == h }
  }

  fun upsert(context: Context, account: RememberedAccount) {
    val rest = all(context).filterNot { it.playerId == account.playerId }
    // Over the ceiling the least recently used falls off.
    write(context, (listOf(account) + rest).take(MAX))
  }

  fun remove(context: Context, playerId: String) {
    write(context, all(context).filterNot { it.playerId == playerId })
  }

  fun removeByToken(context: Context, quickToken: String) {
    write(context, all(context).filterNot { it.quickToken == quickToken })
  }

  fun clear(context: Context) = write(context, emptyList())

  private fun write(context: Context, list: List<RememberedAccount>) {
    try {
      val arr = JSONArray()
      list.forEach { a ->
        arr.put(
          JSONObject()
            .put("player_id", a.playerId)
            .put("name", a.name)
            .put("username", a.username ?: JSONObject.NULL)
            .put("avatar", a.avatar ?: JSONObject.NULL)
            .put("quick_token", a.quickToken)
            .put("session_hash", a.sessionHash)
            .put("last_used_at", a.lastUsedAt),
        )
      }
      prefs(context).edit().putString(KEY, arr.toString()).apply()
    } catch (_: Exception) {
      // Best-effort, like TokenStore: never crash sign-in over the convenience list.
    }
  }

  private fun parse(raw: String): List<RememberedAccount> {
    val arr = JSONArray(raw)
    return buildList {
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val id = o.optString("player_id").takeIf { it.isNotBlank() } ?: continue
        val qt = o.optString("quick_token").takeIf { it.isNotBlank() } ?: continue
        fun opt(k: String) = o.optString(k).takeIf { it.isNotBlank() && it != "null" }
        add(
          RememberedAccount(
            playerId = id,
            name = opt("name") ?: "Player",
            username = opt("username"),
            avatar = opt("avatar"),
            quickToken = qt,
            sessionHash = o.optString("session_hash"),
            lastUsedAt = o.optLong("last_used_at", 0L),
          ),
        )
      }
    }
  }
}
