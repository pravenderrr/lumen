package com.example.data.network

import com.example.config.AppConfig
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.util.concurrent.TimeUnit

class OkHttpDownloader(
    private val client: OkHttpClient = buildDefaultClient(),
) : Downloader() {

    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val hasContentTypeHeader = headers.keys.any { it.equals("Content-Type", ignoreCase = true) }
        val requestBody = dataToSend?.toRequestBody(
            if (hasContentTypeHeader) null else "application/json".toMediaTypeOrNull(),
        )
        val reqBuilder = okhttp3.Request.Builder()
            .method(
                httpMethod,
                if (httpMethod == "POST" || httpMethod == "PUT") {
                    requestBody ?: ByteArray(0).toRequestBody()
                } else null,
            )
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")

        for ((headerName, headerValues) in headers) {
            reqBuilder.removeHeader(headerName)
            for (value in headerValues) {
                reqBuilder.addHeader(headerName, value)
            }
        }

        client.newCall(reqBuilder.build()).execute().use { okResponse ->
            if (okResponse.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", url)
            }

            val bodyString = okResponse.body?.string() ?: ""
            val latestUrl = okResponse.request.url.toString()
            val responseHeaders = okResponse.headers.toMultimap()
            val code = okResponse.code
            val message = okResponse.message

            return Response(code, message, responseHeaders, bodyString, latestUrl)
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        fun buildDefaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(AppConfig.HTTP_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(AppConfig.HTTP_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()

        /**
         * Dedicated streaming OkHttpClient for ExoPlayer OkHttpDataSource.
         * Keeps zero custom headers/interceptors that could interfere with YouTube CDN byte-range requests.
         */
        fun buildStreamingClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(AppConfig.HTTP_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(AppConfig.HTTP_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()

        /**
         * Dedicated high-throughput OkHttpClient for parallel byte-range downloads.
         */
        fun buildDownloadClient(): OkHttpClient {
            val dispatcher = okhttp3.Dispatcher().apply {
                maxRequests = AppConfig.DOWNLOAD_MAX_REQUESTS_PER_HOST * 2
                maxRequestsPerHost = AppConfig.DOWNLOAD_MAX_REQUESTS_PER_HOST
            }
            val pool = okhttp3.ConnectionPool(
                AppConfig.DOWNLOAD_POOL_MAX_IDLE,
                AppConfig.DOWNLOAD_POOL_KEEP_ALIVE_MIN,
                TimeUnit.MINUTES,
            )
            return OkHttpClient.Builder()
                .dispatcher(dispatcher)
                .connectionPool(pool)
                .connectTimeout(AppConfig.HTTP_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
                .readTimeout(AppConfig.DOWNLOAD_HTTP_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .build()
        }
    }
}
