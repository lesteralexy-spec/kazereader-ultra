package io.github.landwarderer.futon.core.network

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.landwarderer.futon.BuildConfig
import io.github.landwarderer.futon.core.network.cookies.AndroidCookieJar
import io.github.landwarderer.futon.core.network.cookies.MutableCookieJar
import io.github.landwarderer.futon.core.network.cookies.PreferencesCookieJar
import io.github.landwarderer.futon.core.network.imageproxy.ImageProxyInterceptor
import io.github.landwarderer.futon.core.network.imageproxy.RealImageProxyInterceptor
import io.github.landwarderer.futon.core.network.proxy.ProxyProvider
import io.github.landwarderer.futon.core.prefs.AppSettings
import io.github.landwarderer.futon.core.util.ext.assertNotInMainThread
import io.github.landwarderer.futon.core.util.ext.printStackTraceDebug
import io.github.landwarderer.futon.local.data.LocalStorageManager
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.brotli.BrotliInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Provider
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface NetworkModule {

    @Binds
    fun bindCookieJar(androidCookieJar: MutableCookieJar): CookieJar

    @Binds
    fun bindImageProxyInterceptor(impl: RealImageProxyInterceptor): ImageProxyInterceptor

    companion object {

        private const val MAX_CONCURRENT_REQUESTS = 128
        private const val MAX_REQUESTS_PER_HOST = 16
        private const val CONNECTION_POOL_MAX_IDLE = 32
        private const val CONNECTION_POOL_KEEP_ALIVE_MINUTES = 5L

        @Provides
        @Singleton
        fun provideCookieJar(
            @ApplicationContext context: Context
        ): MutableCookieJar = runCatching {
            AndroidCookieJar()
        }.getOrElse { e ->
            e.printStackTraceDebug("NetworkModule::provideCookieJar")
            // WebView is not available
            PreferencesCookieJar(context)
        }

        @Provides
        @Singleton
        fun provideHttpCache(
            localStorageManager: LocalStorageManager,
        ): Cache = localStorageManager.createHttpCache()

        @Provides
        @Singleton
        @BaseHttpClient
        fun provideBaseHttpClient(
            @ApplicationContext contextProvider: Provider<Context>,
            cache: Cache,
            cookieJar: CookieJar,
            settings: AppSettings,
            proxyProvider: ProxyProvider,
        ): OkHttpClient = OkHttpClient.Builder().apply {
            assertNotInMainThread()
            val highThroughputDispatcher = Dispatcher().apply {
                maxRequests = MAX_CONCURRENT_REQUESTS
                maxRequestsPerHost = MAX_REQUESTS_PER_HOST
            }
            dispatcher(highThroughputDispatcher)
            connectionPool(
                ConnectionPool(
                    CONNECTION_POOL_MAX_IDLE,
                    CONNECTION_POOL_KEEP_ALIVE_MINUTES,
                    TimeUnit.MINUTES,
                ),
            )
            fastFallback(true)
            retryOnConnectionFailure(true)
            connectTimeout(12, TimeUnit.SECONDS)
            readTimeout(30, TimeUnit.SECONDS)
            writeTimeout(20, TimeUnit.SECONDS)
            pingInterval(20, TimeUnit.SECONDS)
            cookieJar(cookieJar)
            proxySelector(proxyProvider.selector)
            proxyAuthenticator(proxyProvider.authenticator)
            dns(DoHManager(cache, settings))
            if (settings.isSSLBypassEnabled) {
                disableCertificateVerification()
            } else {
                installExtraCertificates(contextProvider.get())
            }
            cache(cache)
            addInterceptor(BrotliInterceptor)
            //addInterceptor(GZipInterceptor())
            addInterceptor(CloudFlareInterceptor())
            addInterceptor(RateLimitInterceptor())
        }.build()

        @Provides
        @Singleton
        @MangaHttpClient
        fun provideMangaHttpClient(
            @BaseHttpClient baseClient: OkHttpClient,
            commonHeadersInterceptor: CommonHeadersInterceptor,
        ): OkHttpClient = baseClient.newBuilder().apply {
            addNetworkInterceptor(CacheLimitInterceptor())
            addInterceptor(commonHeadersInterceptor)
        }.build()

        @Provides
        @Singleton
        fun provideJson(): Json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    }
}
