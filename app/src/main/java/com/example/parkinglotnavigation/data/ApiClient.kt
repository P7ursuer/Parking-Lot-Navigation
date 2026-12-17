package com.example.parkinglotnavigation.data

import android.util.Log
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 后端返回的业务错误（HTTP 4xx/5xx），message 可直接展示给用户 */
class ApiError(val status: Int, message: String, val code: String?) : IOException(message)

/**
 * 极简 HTTP 客户端：使用 HttpURLConnection + org.json，避免引入额外网络框架依赖。
 * 所有接口均为 JSON 出入参。
 */
class ApiClient(private val baseUrl: String) {

    fun get(path: String, token: String? = null): JSONObject = request("GET", path, null, token)

    fun post(path: String, body: JSONObject?, token: String? = null): JSONObject =
        request("POST", path, body, token)

    fun delete(path: String, token: String? = null): JSONObject = request("DELETE", path, null, token)

    private fun request(method: String, path: String, body: JSONObject?, token: String?): JSONObject {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 5_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val error = runCatching { JSONObject(text) }.getOrNull()
                val message = error?.optString("error")?.takeUnless { it.isBlank() }
                    ?: "请求失败（HTTP $status）"
                throw ApiError(status, message, error?.optString("code")?.takeUnless { it.isBlank() })
            }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: ApiError) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "$method $path 请求失败", e)
            throw e
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TAG = "ApiClient"
    }
}
