package app.gymlog.wear

import android.content.Context
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Firebase через REST, без Play-сервісів і без реєстрації Android-додатка в консолі:
 * вхід поштою й паролем (Identity Toolkit) і документи Firestore того ж проєкту, що й у веб-апки.
 */
class Api(ctx: Context) {
    companion object {
        // Той самий публічний конфіг, що й у веб-апці (ключ Firebase не секретний — доступ обмежують правила Firestore)
        const val API_KEY = "AIzaSyCTGbEgwVjChx4uw1gYKgat5Paj80EdmYw"
        const val PROJECT = "gym-log-ae0e2"
        private const val DOCS = "https://firestore.googleapis.com/v1/projects/$PROJECT/databases/(default)/documents"
    }

    class HttpError(val code: Int, val body: String) : IOException("HTTP $code: $body")

    private val prefs = ctx.getSharedPreferences("auth", Context.MODE_PRIVATE)
    private var idToken: String? = null
    private var idExp = 0L

    val email: String get() = prefs.getString("email", "") ?: ""
    val uid: String get() = prefs.getString("uid", "") ?: ""
    val signedIn: Boolean get() = !prefs.getString("refresh", null).isNullOrEmpty()

    private fun http(method: String, url: String, body: String?, contentType: String = "application/json", auth: Boolean = false): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000
        c.readTimeout = 20000
        if (auth) c.setRequestProperty("Authorization", "Bearer " + token())
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "$contentType; charset=utf-8")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        c.disconnect()
        if (code !in 200..299) throw HttpError(code, text)
        return text
    }

    fun signIn(email: String, password: String) {
        val b = JSONObject().put("email", email).put("password", password).put("returnSecureToken", true)
        val r = JSONObject(http("POST", "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=$API_KEY", b.toString()))
        idToken = r.getString("idToken")
        idExp = System.currentTimeMillis() + (r.optString("expiresIn", "3600").toLong() - 120) * 1000
        prefs.edit().putString("refresh", r.getString("refreshToken")).putString("uid", r.getString("localId")).putString("email", email).apply()
    }

    fun signOut() {
        idToken = null; idExp = 0
        prefs.edit().clear().apply()
    }

    @Synchronized
    private fun token(): String {
        val t = idToken
        if (t != null && System.currentTimeMillis() < idExp) return t
        val rt = prefs.getString("refresh", null) ?: throw HttpError(401, "not signed in")
        val body = "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(rt, "UTF-8")
        val r = JSONObject(http("POST", "https://securetoken.googleapis.com/v1/token?key=$API_KEY", body, "application/x-www-form-urlencoded"))
        idToken = r.getString("id_token")
        idExp = System.currentTimeMillis() + (r.optString("expires_in", "3600").toLong() - 120) * 1000
        prefs.edit().putString("refresh", r.getString("refresh_token")).putString("uid", r.getString("user_id")).apply()
        return idToken!!
    }

    /** Документ {j: рядок JSON, u: число} або null, якщо його немає. */
    data class Doc(val j: String?, val u: Long, val del: Boolean)

    fun getDoc(path: String): Doc? {
        val txt = try {
            http("GET", "$DOCS/users/$uid/$path", null, auth = true)
        } catch (e: HttpError) {
            if (e.code == 404) return null else throw e
        }
        val f = JSONObject(txt).optJSONObject("fields") ?: return null
        val j = f.optJSONObject("j")?.optString("stringValue")
        val uo = f.optJSONObject("u")
        val u = when {
            uo == null -> 0L
            uo.has("integerValue") -> uo.getString("integerValue").toLong()
            uo.has("doubleValue") -> uo.getDouble("doubleValue").toLong()
            else -> 0L
        }
        val del = f.optJSONObject("del")?.optBoolean("booleanValue") ?: false
        return Doc(j, u, del)
    }

    fun putDoc(path: String, j: String, u: Long) {
        val body = JSONObject().put("fields", JSONObject()
            .put("j", JSONObject().put("stringValue", j))
            .put("u", JSONObject().put("integerValue", u.toString())))
        http("PATCH", "$DOCS/users/$uid/$path", body.toString(), auth = true)
    }
}
