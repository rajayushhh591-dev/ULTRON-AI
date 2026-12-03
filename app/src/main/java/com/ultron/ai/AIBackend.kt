
package com.ultron.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AIBackend {

    // Replace this with your HTTPS backend URL when deployed.
    private const val BACKEND_URL =
        "https://YOUR-BACKEND-DOMAIN.com/api/chat"

    suspend fun sendMessage(
        message: String
    ): Result<String> = withContext(Dispatchers.IO) {

        if (message.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Message cannot be empty.")
            )
        }

        var connection: HttpURLConnection? = null

        try {
            val url = URL(BACKEND_URL)

            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 30000
                doOutput = true

                setRequestProperty(
                    "Content-Type",
                    "application/json; charset=utf-8"
                )

                setRequestProperty(
                    "Accept",
                    "application/json"
                )
            }

            val requestBody = JSONObject().apply {
                put("message", message)
                put("assistant", AIConfig.APP_NAME)
                put("personality", AIConfig.AI_PERSONALITY)
            }

            connection.outputStream.use { output ->
                output.write(
                    requestBody.toString().toByteArray(Charsets.UTF_8)
                )
            }

            val statusCode = connection.responseCode

            val responseStream =
                if (statusCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

            val responseText = responseStream
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()

            if (statusCode !in 200..299) {
                throw IllegalStateException(
                    "Backend returned HTTP $statusCode"
                )
            }

            val responseJson = JSONObject(responseText)

            val reply = responseJson.optString("reply")

            if (reply.isBlank()) {
                throw IllegalStateException(
                    "Backend returned an empty reply."
                )
            }

            Result.success(reply)

        } catch (exception: Exception) {
            Result.failure(exception)
        } finally {
            connection?.disconnect()
        }
    }
}
