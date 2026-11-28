package app.wannianli.data

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

/** 后端返回的业务错误（ok=false）。 */
class ApiException(val code: String, override val message: String) : Exception(message)

/**
 * 极简 HTTP 客户端（HttpURLConnection + org.json，不引入新依赖）。
 *
 * 服务端：`https://8-141-101-195.sslip.io/wnl`（自建，见 server/README）。
 */
object ApiClient {

    /** 由 BuildConfig 注入，见 app/build.gradle.kts。 */
    var baseUrl: String = app.wannianli.BuildConfig.WNL_API_BASE

    suspend fun post(path: String, body: JSONObject, token: String? = null): JSONObject =
        request("POST", path, body, token)

    suspend fun put(path: String, body: JSONObject, token: String? = null): JSONObject =
        request("PUT", path, body, token)

    suspend fun get(path: String, token: String? = null): JSONObject =
        request("GET", path, null, token)

    suspend fun delete(path: String, token: String? = null): JSONObject =
        request("DELETE", path, null, token)

    private suspend fun request(
        method: String,
        path: String,
        body: JSONObject?,
        token: String?,
    ): JSONObject = withContext(Dispatchers.IO) {
        val url = URL(baseUrl.trimEnd('/') + path)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            body?.let { payload ->
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: throw ApiException("bad_response", "服务器返回异常（HTTP $code）")
            if (!json.optBoolean("ok", false)) {
                throw ApiException(json.optString("code", "error"), json.optString("message", "请求失败"))
            }
            json.optJSONObject("data") ?: JSONObject()
        } finally {
            conn.disconnect()
        }
    }

    /** 便于日志定位：设备型号 + 版本。 */
    fun userAgent(): String = "WanNianLi-Android/${Build.MODEL}"
}
