@file:OptIn(ExperimentalCoilApi::class)

/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.utils

import com.metrolist.shared.settings.OfflineMode
import coil3.request.crossfade
import android.content.Context
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.network.DeDupeConcurrentRequestStrategy
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.ImageResult
import coil3.request.SuccessResult
import com.metrolist.android.playback.DownloadedArtwork
import com.metrolist.shared.network.ArtworkResponseSizeLimitInterceptor
import com.metrolist.shared.network.PublicArtworkDns
import com.metrolist.shared.network.sharedOkHttpClient
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.storage.ResizableImageDiskCache
import com.metrolist.shared.utils.ArtworkSizingInterceptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import java.util.concurrent.TimeUnit

fun createAppImageLoader(context: Context): ImageLoader {
    val appContext = context.applicationContext
    val maxImageCacheSize = Settings.shared.maxImageCacheSize
    val memoryCacheRatio = 0.25
    val okHttpClient =
        sharedOkHttpClient
            .newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            // OkHttp's default of 5 requests per host makes cover grids queue up.
            .dispatcher(
                okhttp3.Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 16
                },
            )
            .dns(PublicArtworkDns)
            .addNetworkInterceptor(ArtworkResponseSizeLimitInterceptor)
            .build()

    // Open the cover servers' connections early, so the first covers skip DNS and TLS setup.
    if (Settings.shared.offlineMode == OfflineMode.OFF) {
        listOf("https://lh3.googleusercontent.com", "https://yt3.googleusercontent.com", "https://i.ytimg.com").forEach { host ->
            okHttpClient
                .newCall(okhttp3.Request.Builder().url("$host/generate_204").head().build())
                .enqueue(
                    object : okhttp3.Callback {
                        override fun onFailure(call: okhttp3.Call, e: java.io.IOException) = Unit

                        override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) = response.close()
                    },
                )
        }
    }

    lateinit var imageLoader: ImageLoader
    imageLoader =
        ImageLoader
            .Builder(appContext)
            .components {
                add(DownloadedArtworkFallbackInterceptor(appContext))
                add(ArtworkSizingInterceptor { imageLoader })
                add(
                    OkHttpNetworkFetcherFactory(
                        concurrentRequestStrategy = { DeDupeConcurrentRequestStrategy() },
                        callFactory = { okHttpClient },
                    ),
                )
            }.memoryCache {
                MemoryCache
                    .Builder()
                    .maxSizeBytes((Runtime.getRuntime().maxMemory() * memoryCacheRatio).toLong())
                    .build()
            }.diskCache {
                ResizableImageDiskCache(
                    appContext.cacheDir
                        .resolve("coil")
                        .absolutePath
                        .toPath(),
                    maxImageCacheSize * 1024 * 1024L,
                )
            }.crossfade(180)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .build()
    return imageLoader
}

private class DownloadedArtworkFallbackInterceptor(
    context: Context,
) : Interceptor {
    private val artwork = DownloadedArtwork(context)

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String ?: return chain.proceed()
        if (!url.startsWith("https://")) return chain.proceed()

        val result = chain.proceed()
        if (result is SuccessResult) return result
        val file = withContext(Dispatchers.IO) { artwork.file(url).takeIf { it.length() > 0 } } ?: return result
        val fallback =
            chain
                .withRequest(
                    request
                        .newBuilder()
                        .data(file)
                        .memoryCacheKey(null as String?)
                        .diskCacheKey(null)
                        .build(),
                ).proceed()
        return if (fallback is SuccessResult) fallback.copy(request = request) else result
    }
}
