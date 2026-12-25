package com.example.parkinglotnavigation.data

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 后端返回的业务错误（HTTP 4xx/5xx），message 可直接展示给用户 */
class ApiError(val status: Int, message: String, val code: String?) : IOException(message)

/** 条件 GET 结果：body 为空表示 304，可直接复用本地缓存 */
data class EtagResponse(val body: JSONObject?, val etag: String?)

/**
 * 极简 HTTP 客户端：使用 HttpURLConnection + org.json，避免引入额外网络框架依赖。
 * 所有接口均为 JSON 出入参。
 */
class ApiClient(private val baseUrl: String) {

    fun get(path: String, token: String? = null): JSONObject = request("GET", path, null, token)

    fun post(path: String, body: JSONObject?, token: String? = null): JSONObject =
        request("POST", path, body, token)

    fun delete(path: String, token: String? = null): JSONObject = request("DELETE", path, null, token)

    /** 列表接口：服务端直接返回 JSON 数组（如我的车牌、发票、退款） */
    fun getArray(path: String, token: String? = null): JSONArray {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val error = runCatching { JSONObject(text) }.getOrNull()
                val message = error?.optString("error")?.takeUnless { it.isBlank() }
                    ?: "请求失败（HTTP $status）"
                throw ApiError(status, message, error?.optString("code")?.takeUnless { it.isBlank() })
            }
            return if (text.isBlank()) JSONArray() else JSONArray(text)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * 条件 GET：携带 If-None-Match，服务端返回 304 时 body 为 null。
     * 用于车位状态包 5 秒轮询，避免重复传输。
     */
    fun getWithEtag(path: String, token: String?, etag: String?): EtagResponse {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
            if (!etag.isNullOrBlank()) setRequestProperty("If-None-Match", etag)
        }
        try {
            val status = connection.responseCode
            if (status == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return EtagResponse(null, connection.getHeaderField("ETag") ?: etag)
            }
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val error = runCatching { JSONObject(text) }.getOrNull()
                val message = error?.optString("error")?.takeUnless { it.isBlank() }
                    ?: "请求失败（HTTP $status）"
                throw ApiError(status, message, error?.optString("code")?.takeUnless { it.isBlank() })
            }
            return EtagResponse(
                if (text.isBlank()) JSONObject() else JSONObject(text),
                connection.getHeaderField("ETag")
            )
        } finally {
            connection.disconnect()
        }
    }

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
