package com.haraan.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

data class RequestOtpResult(
  val verificationToken: String,
  val phone: String,
  val message: String,
  val expiresInSeconds: Int,
)

data class VerifyOtpResult(
  val token: String,
  val userName: String,
  val message: String,
)

/**
 * Result of verifying an email code. Existing users come back logged in ([newUser] = false,
 * [token] set). A brand-new email comes back verified-but-not-registered ([newUser] = true,
 * [token] null) — the caller then collects name + date of birth and calls [completeProfile].
 */
data class VerifyEmailResult(
  val newUser: Boolean,
  val token: String?,
  val userName: String?,
  val verificationToken: String?,
  val message: String,
)

data class QuickCheck(val enabled: Boolean, val valid: List<Boolean>)

sealed interface QuickLoginOutcome {
  data class SignedIn(val token: String, val nextQuickToken: String?) : QuickLoginOutcome
  /** [keep] false: the key is dead (expired, revoked, switched off) — forget the account here. */
  data class Failed(val message: String, val keep: Boolean) : QuickLoginOutcome
}

class HaraanAuthRepository(
  // Single source of truth — reaches the local server via `adb reverse` on both
  // emulator and physical device. Hardcoding 10.0.2.2 broke login on real phones.
  private val baseUrl: String = ApiConfig.BASE_URL,
) {
  suspend fun requestOtp(phone: String): RequestOtpResult = withContext(Dispatchers.IO) {
    val response = postJson(
      path = "/api/auth/whatsapp/request",
      jsonBody = JSONObject().put("phone", phone),
    )

    if (response.code !in 200..299) {
      throw IllegalStateException(parseErrorMessage(response.body, "Unable to request OTP."))
    }

    val json = JSONObject(response.body)
    RequestOtpResult(
      verificationToken = json.getString("verificationToken"),
      phone = json.optString("phone", phone),
      message = json.optString("message", "OTP sent to WhatsApp."),
      expiresInSeconds = json.optInt("expiresIn", 300),
    )
  }

  suspend fun verifyOtp(verificationToken: String, otp: String): VerifyOtpResult = withContext(Dispatchers.IO) {
    val response = postJson(
      path = "/api/auth/whatsapp/verify",
      jsonBody = JSONObject()
        .put("verification_token", verificationToken)
        .put("otp", otp),
    )

    if (response.code !in 200..299) {
      throw IllegalStateException(parseErrorMessage(response.body, "Invalid OTP. Please try again."))
    }

    val json = JSONObject(response.body)
    val user = json.getJSONObject("user")
    VerifyOtpResult(
      token = json.getString("token"),
      userName = user.optString("name", "Haraan user"),
      message = json.optString("message", "Login successful via WhatsApp."),
    )
  }

  // ── Email OTP: currently UNUSED by the UI ──────────────────────────────────
  // The login screen offers Google + WhatsApp OTP only (2026-07-17). These are kept,
  // not deleted, on purpose: a handful of accounts exist with a real email and no
  // phone, and WhatsApp OTP keys on the phone — so if email login has to come back
  // for them, it's a screen change, not a rewrite. The `/api/auth/email/` endpoints
  // are still live. Delete both sides together if email login is retired for good.

  /**
   * Step 1 of email login: request a code for [email] only. Whether the account is new is
   * decided by the backend and reported back on verify — not here.
   */
  suspend fun requestEmailOtp(email: String): RequestOtpResult = withContext(Dispatchers.IO) {
    val response = postJson(path = "/api/auth/email/request", jsonBody = JSONObject().put("email", email))

    if (response.code !in 200..299) {
      throw IllegalStateException(parseErrorMessage(response.body, "Unable to send the code."))
    }

    val json = JSONObject(response.body)
    RequestOtpResult(
      verificationToken = json.getString("verificationToken"),
      phone = json.optString("email", email),
      message = json.optString("message", "A login code has been sent to your email."),
      expiresInSeconds = json.optInt("expiresIn", 300),
    )
  }

  /** Step 2: verify the code. Existing users get a token; new users get sent to profile setup. */
  suspend fun verifyEmailOtp(verificationToken: String, otp: String): VerifyEmailResult = withContext(Dispatchers.IO) {
    val response = postJson(
      path = "/api/auth/email/verify",
      jsonBody = JSONObject()
        .put("verification_token", verificationToken)
        .put("otp", otp),
    )

    if (response.code !in 200..299) {
      throw IllegalStateException(parseErrorMessage(response.body, "Invalid code. Please try again."))
    }

    val json = JSONObject(response.body)
    val newUser = json.optBoolean("newUser", false)
    val user = json.optJSONObject("user")
    VerifyEmailResult(
      newUser = newUser,
      token = json.optString("token").takeIf { it.isNotBlank() },
      userName = user?.optString("name"),
      verificationToken = json.optString("verificationToken").takeIf { it.isNotBlank() } ?: verificationToken,
      message = json.optString("message", if (newUser) "Email verified." else "Login successful."),
    )
  }

  /** Step 3 (new users only): submit name + date of birth (yyyy-MM-dd) to create the account. */
  suspend fun completeEmailProfile(verificationToken: String, name: String, dateOfBirth: String): VerifyOtpResult =
    withContext(Dispatchers.IO) {
      val response = postJson(
        path = "/api/auth/email/complete",
        jsonBody = JSONObject()
          .put("verification_token", verificationToken)
          .put("name", name)
          .put("date_of_birth", dateOfBirth),
      )

      if (response.code !in 200..299) {
        throw IllegalStateException(parseErrorMessage(response.body, "Couldn't finish sign-up. Please try again."))
      }

      val json = JSONObject(response.body)
      val user = json.getJSONObject("user")
      VerifyOtpResult(
        token = json.getString("token"),
        userName = user.optString("name", "Haraan user"),
        message = json.optString("message", "Welcome to Haraan!"),
      )
    }

  /**
   * Email + password sign-in — the same credential the website accepts, and the
   * app's primary email path (it replaced WhatsApp OTP on the login screen).
   * Mirrors the web: an unknown email creates the account, a known one is verified,
   * so there is no separate "sign up" call. [name] is only used when creating.
   */
  suspend fun passwordLogin(email: String, password: String, name: String? = null): VerifyOtpResult =
    withContext(Dispatchers.IO) {
      val body = JSONObject()
        .put("email", email.trim())
        .put("password", password)
      if (!name.isNullOrBlank()) body.put("name", name.trim())

      val response = postJson(path = "/api/auth/password", jsonBody = body)

      if (response.code !in 200..299) {
        throw IllegalStateException(parseErrorMessage(response.body, "Couldn't sign you in. Please try again."))
      }

      val json = JSONObject(response.body)
      val user = json.getJSONObject("user")
      VerifyOtpResult(
        token = json.getString("token"),
        userName = user.optString("name", "Haraan user"),
        message = json.optString("message", "Login successful."),
      )
    }

  /**
   * Step 1 of "Continue with phone": ask the backend to send the code over WhatsApp
   * (MSG91). Returns the WhatsApp session token when it went out, or `null` meaning
   * "use the SMS path" — the caller then runs the Firebase flow.
   *
   * This never throws for a routing answer. The backend deliberately reports `sms`
   * for EVERY reason WhatsApp couldn't be used (unapproved template, no credentials,
   * number not on WhatsApp, provider outage), because a login is the one message
   * with nothing behind it: if it doesn't arrive, the person cannot get in. A
   * transport failure reaching the backend at all is treated the same way — fall
   * back rather than strand the user.
   */
  suspend fun phoneOtpStart(e164: String): String? = withContext(Dispatchers.IO) {
    val response = runCatching {
      postJson(path = "/api/auth/phone-otp/start", jsonBody = JSONObject().put("phone", e164))
    }.getOrNull() ?: return@withContext null

    if (response.code !in 200..299) return@withContext null

    val json = runCatching { JSONObject(response.body) }.getOrNull() ?: return@withContext null
    if (json.optString("channel") != "whatsapp") return@withContext null
    json.optString("token").takeIf { it.isNotBlank() }
  }

  /**
   * Step 2 of the WhatsApp path: confirm the typed code against the session from
   * [phoneOtpStart] and exchange it for an app JWT. Errors here ARE surfaced — by
   * this point the user has a code in hand, so "that code is not right" is real
   * feedback, not a routing decision.
   */
  suspend fun phoneOtpVerify(token: String, code: String, name: String? = null): VerifyOtpResult =
    withContext(Dispatchers.IO) {
      val body = JSONObject().put("token", token).put("code", code)
      if (!name.isNullOrBlank()) body.put("name", name.trim())

      val response = postJson(path = "/api/auth/phone-otp/verify", jsonBody = body)

      if (response.code !in 200..299) {
        throw IllegalStateException(parseErrorMessage(response.body, "Phone sign-in failed. Please try again."))
      }

      val json = JSONObject(response.body)
      val user = json.getJSONObject("user")
      VerifyOtpResult(
        token = json.getString("token"),
        userName = user.optString("name", "Haraan user"),
        message = json.optString("message", "Welcome to Haraan!"),
      )
    }

  /**
   * "Continue with phone": exchange a Firebase phone-auth ID token (from [PhoneAuthHelper])
   * for an app JWT. The backend verifies the token with Firebase and finds-or-creates the
   * account by the verified E.164 number, matching the website's phone login. [name] is only
   * used when creating a brand-new account.
   */
  suspend fun firebasePhoneLogin(idToken: String, name: String? = null): VerifyOtpResult =
    withContext(Dispatchers.IO) {
      val body = JSONObject().put("id_token", idToken)
      if (!name.isNullOrBlank()) body.put("name", name.trim())

      val response = postJson(path = "/api/auth/firebase-phone", jsonBody = body)

      if (response.code !in 200..299) {
        throw IllegalStateException(parseErrorMessage(response.body, "Phone sign-in failed. Please try again."))
      }

      val json = JSONObject(response.body)
      val user = json.getJSONObject("user")
      VerifyOtpResult(
        token = json.getString("token"),
        userName = user.optString("name", "Haraan user"),
        message = json.optString("message", "Welcome to Haraan!"),
      )
    }

  /**
   * "Continue with Google": exchange a Google ID token (from Credential Manager) for an app
   * JWT. The backend verifies the token with Google and creates the account on first sign-in,
   * so there's no separate profile step — the name comes from the Google account.
   */
  suspend fun googleSignIn(idToken: String): VerifyOtpResult = withContext(Dispatchers.IO) {
    val response = postJson(path = "/api/auth/google", jsonBody = JSONObject().put("id_token", idToken))

    if (response.code !in 200..299) {
      throw IllegalStateException(parseErrorMessage(response.body, "Google sign-in failed. Please try again."))
    }

    val json = JSONObject(response.body)
    val user = json.getJSONObject("user")
    VerifyOtpResult(
      token = json.getString("token"),
      userName = user.optString("name", "Haraan user"),
      message = json.optString("message", "Welcome to Haraan!"),
    )
  }

  /**
   * End [token]'s session on the SERVER, not just on this device.
   *
   * A token minted for a device (it carries `sid`) signs out just this phone and frees its
   * device slot. A session from before device limits has nothing narrower to revoke, so the
   * backend bumps the account's token_version and ends it on every device.
   *
   * Returns false when the call didn't land. Callers still forget the token locally in
   * that case: leaving an account the user asked to remove sitting in the switcher is
   * worse than leaving a token alive on the server until it expires.
   */
  suspend fun logout(token: String): Boolean = withContext(Dispatchers.IO) {
    val connection = (URL(baseUrl.trimEnd('/') + "/api/auth/logout").openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      connectTimeout = 15000
      readTimeout = 15000
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Accept", "application/json")
      setRequestProperty("Authorization", "Bearer $token")
    }
    try {
      connection.outputStream.use { it.write("{}".toByteArray()) }
      // 401 counts as done: the session was already dead, which is the desired end state.
      connection.responseCode in 200..299 || connection.responseCode == 401
    } catch (_: Exception) {
      false
    } finally {
      connection.disconnect()
    }
  }

  // ── One-tap "Continue as …" (QuickLoginController on the server) ─────────────────────

  /** Signed in: ask for this phone's one-tap key for the account. Null when off or unreachable. */
  suspend fun rememberThisPhone(session: String): String? = withContext(Dispatchers.IO) {
    runCatching {
      val r = postJson("/api/auth/quick-login/remember", JSONObject(), bearer = session)
      if (r.code !in 200..299) return@runCatching null
      val json = JSONObject(r.body)
      if (!json.optBoolean("enabled", false)) null else json.optString("quick_token").takeIf { it.startsWith("qt_") }
    }.getOrNull()
  }

  /** Which of these keys still work from this phone; null when the server could not be asked. */
  suspend fun checkQuickTokens(tokens: List<String>): QuickCheck? = withContext(Dispatchers.IO) {
    runCatching {
      val r = postJson("/api/auth/quick-login/check", JSONObject().put("quick_tokens", org.json.JSONArray(tokens)))
      if (r.code !in 200..299) return@runCatching null
      val json = JSONObject(r.body)
      val arr = json.optJSONArray("valid")
      QuickCheck(
        enabled = json.optBoolean("enabled", false),
        valid = tokens.indices.map { arr?.optBoolean(it, false) ?: false },
      )
    }.getOrNull()
  }

  /** Trade a one-tap key for a session. */
  suspend fun quickLogin(quickToken: String): QuickLoginOutcome = withContext(Dispatchers.IO) {
    val r = try {
      postJson("/api/auth/quick-login", JSONObject().put("quick_token", quickToken))
    } catch (e: Exception) {
      return@withContext QuickLoginOutcome.Failed("Couldn't reach Haraan. Check your connection and try again.", keep = true)
    }
    when {
      r.code in 200..299 -> {
        val json = JSONObject(r.body)
        QuickLoginOutcome.SignedIn(
          token = json.getString("token"),
          nextQuickToken = json.optString("quick_token").takeIf { it.startsWith("qt_") },
        )
      }
      // Expired, revoked, off, or suspended: this key will never work again.
      r.code == 401 || r.code == 403 -> QuickLoginOutcome.Failed(
        // The server sends a code in "error" and the sentence in "message".
        runCatching { JSONObject(r.body).optString("message") }.getOrNull()?.takeIf { it.isNotBlank() }
          ?: "Please sign in again to continue.",
        keep = false,
      )
      else -> QuickLoginOutcome.Failed(parseErrorMessage(r.body, "Couldn't sign you in. Try again."), keep = true)
    }
  }

  /** "Remove from this phone". Best effort — the key is forgotten locally either way. */
  suspend fun forgetQuickToken(quickToken: String) = withContext(Dispatchers.IO) {
    runCatching { postJson("/api/auth/quick-login/forget", JSONObject().put("quick_token", quickToken)) }
    Unit
  }

  private fun postJson(path: String, jsonBody: JSONObject, bearer: String? = null): HttpResult {
    val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      doOutput = true
      // Generous: the local Windows dev server has no opcache and bootstraps slowly
      // per request (~3-10s under load). Production responds in well under a second.
      connectTimeout = 30000
      readTimeout = 30000
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("Accept", "application/json")
      // Every sign-in names this phone, so it takes one of the plan's device slots.
      com.haraan.app.data.devices.DeviceIdentity.headersOrEmpty().forEach { (k, v) -> setRequestProperty(k, v) }
      if (bearer != null) setRequestProperty("Authorization", "Bearer $bearer")
    }

    try {
      connection.outputStream.use { outputStream ->
        outputStream.write(jsonBody.toString().toByteArray(Charsets.UTF_8))
      }

      val code = connection.responseCode
      val body = readBody(connection)
      return HttpResult(code = code, body = body)
    } catch (e: SocketTimeoutException) {
      throw IllegalStateException("The server is taking too long to respond. Please try again.")
    } catch (e: ConnectException) {
      throw IllegalStateException("Can't reach the server. Please check your connection.")
    } catch (e: UnknownHostException) {
      throw IllegalStateException("No internet connection. Please check your network.")
    } finally {
      connection.disconnect()
    }
  }

  private fun readBody(connection: HttpURLConnection): String {
    val stream = if (connection.responseCode >= 400) connection.errorStream else connection.inputStream
    if (stream == null) {
      return ""
    }

    return BufferedReader(InputStreamReader(stream)).use { reader ->
      reader.readText()
    }
  }

  private fun parseErrorMessage(body: String, fallback: String): String {
    return try {
      if (body.isBlank()) return fallback
      val json = JSONObject(body)
      // Our own handlers use {"error": …}; Laravel's validator (422) uses
      // {"message": …, "errors": {field: [...]}} — prefer the specific field
      // message so "Your password must be at least 6 characters." reaches the user.
      json.optString("error").takeIf { it.isNotBlank() }
        ?: json.optJSONObject("errors")?.let { errors ->
          errors.keys().asSequence()
            .mapNotNull { errors.optJSONArray(it)?.optString(0) }
            .firstOrNull { it.isNotBlank() }
        }
        ?: json.optString("message").takeIf { it.isNotBlank() }
        ?: fallback
    } catch (_: Exception) {
      fallback
    }
  }

  private data class HttpResult(
    val code: Int,
    val body: String,
  )
}