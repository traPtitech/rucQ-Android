package jp.trap.rucq.api

import android.webkit.CookieManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.serializer
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class APIError : Exception() {
    data object AuthExpired : APIError()
    data class Http(val code: Int, override val message: String) : APIError()
    data object Offline : APIError()
    data object UnknownDelivery : APIError()
    data class Decoding(val detail: String) : APIError()

    val status: Int? get() = (this as? Http)?.code
}

/** WebView のログインで得た Cookie をそのまま API・SSE でも使う。 */
object WebViewCookieJar : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val cm = CookieManager.getInstance()
        cookies.forEach { cm.setCookie(url.toString(), it.toString()) }
        cm.flush()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val raw = CookieManager.getInstance().getCookie(url.toString()) ?: return emptyList()
        return raw.split(";").mapNotNull { Cookie.parse(url, it.trim()) }
    }
}

object APIClient {
    val http: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(WebViewCookieJar)
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json".toMediaType()

    fun url(path: String): String = AppConfig.baseURL + "/" + path.trimStart('/')

    suspend fun send(method: String, path: String, body: String? = null): Pair<ByteArray, Int> {
        val builder = Request.Builder().url(url(path)).header("Accept", "application/json")
        builder.method(method, body?.toRequestBody(jsonType) ?: if (method == "GET" || method == "HEAD") null else ByteArray(0).toRequestBody(null))
        val response = try {
            http.newCall(builder.build()).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw when {
                e is UnknownHostException || e is ConnectException || e is NoRouteToHostException -> APIError.Offline
                e.message == "Canceled" -> APIError.Offline
                method == "GET" -> APIError.Offline
                else -> APIError.UnknownDelivery
            }
        }
        val (data, status, type) = response.use {
            val bytes = try {
                it.body.bytes()
            } catch (e: IOException) {
                throw if (method == "GET") APIError.Offline else APIError.UnknownDelivery
            }
            Triple(bytes, it.code, it.header("Content-Type") ?: "")
        }
        if (status in 300..399 || status == 401) throw APIError.AuthExpired
        if (status !in 200..299) {
            val message = runCatching {
                (JSON.parseToJsonElement(data.decodeToString()) as JsonObject)["message"]
                    ?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull }
            }.getOrNull() ?: ""
            throw APIError.Http(status, message)
        }
        if (status != 204 && data.isNotEmpty() && !type.contains("json")) throw APIError.AuthExpired
        return data to status
    }

    suspend fun <T> get(path: String, serializer: KSerializer<T>): T {
        val (data, _) = send("GET", path)
        return decode(serializer, data)
    }

    suspend inline fun <reified T> get(path: String): T = get(path, serializer())

    suspend fun <T, B> json(method: String, path: String, body: B, bodySerializer: KSerializer<B>, serializer: KSerializer<T>): T {
        val (data, _) = send(method, path, encode(bodySerializer, body))
        return decode(serializer, data)
    }

    suspend inline fun <reified T, reified B> json(method: String, path: String, body: B): T =
        json(method, path, body, serializer<B>(), serializer<T>())

    suspend fun <B> noContent(method: String, path: String, body: B, bodySerializer: KSerializer<B>) {
        send(method, path, encode(bodySerializer, body))
    }

    suspend fun noContent(method: String, path: String) {
        send(method, path, null)
    }

    private fun <B> encode(s: KSerializer<B>, body: B): String =
        try { JSON.encodeToString(s, body) } catch (e: Exception) { throw APIError.Decoding("encode") }

    private fun <T> decode(s: KSerializer<T>, data: ByteArray): T =
        try { JSON.decodeFromString(s, data.decodeToString()) } catch (e: Exception) { throw APIError.Decoding(e.toString()) }
}

suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = cont.resume(response) { _, r, _ -> r.close() }
        override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)
    })
}
