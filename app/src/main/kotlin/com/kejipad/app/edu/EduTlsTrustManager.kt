package com.kejipad.app.edu

import com.kejipad.app.security.SecureTransport
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Course imports use ordinary platform trust. Former host allowlists have no effect. */
object EduTlsTrustManager {
    internal fun checkedTimetableTarget(sourcePage: String?, target: String?): HttpUrl {
        val origin = SecureTransport.parseHttps(sourcePage)
        val destination = SecureTransport.parseHttps(target)
        require(SecureTransport.sameHttpsOrigin(origin, destination)) {
            "教务抓取只允许同一 HTTPS 站点；请核对已登录页面"
        }
        return requireNotNull(destination)
    }

    internal fun buildScopedClient(sourcePage: String?, target: String?): OkHttpClient {
        val endpoint = checkedTimetableTarget(sourcePage, target)
        return SecureTransport.onlyHttps(OkHttpClient.Builder(), "教务抓取只允许 HTTPS")
            .addInterceptor { chain ->
                if (!SecureTransport.sameHttpsOrigin(endpoint, chain.request().url)) {
                    throw IOException("教务抓取拒绝跨站请求")
                }
                chain.proceed(chain.request())
            }
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
