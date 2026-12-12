package app.capytube.data

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Second line of defence. CapyTube never asks for ads in the first place (see FeedParser and
 * StreamResolver); this makes sure a library or a redirect cannot do it behind our back either.
 */
object AdBlock : Interceptor {
    private val hosts = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "googletagservices.com",
        "google-analytics.com", "googletagmanager.com",
    )
    private val paths = listOf("/pagead/", "/api/stats/ads", "/ptracking", "/get_midroll_", "/youtubei/v1/player/ad_break")

    fun isAd(url: HttpUrl): Boolean =
        hosts.any { url.host == it || url.host.endsWith(".$it") } ||
            paths.any { url.encodedPath.startsWith(it) }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!isAd(request.url)) return chain.proceed(request)
        return Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(204).message("Blocked").body("".toResponseBody()).build()
    }
}
