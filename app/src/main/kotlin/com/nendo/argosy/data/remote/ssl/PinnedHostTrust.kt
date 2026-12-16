package com.nendo.argosy.data.remote.ssl

import com.nendo.argosy.util.Logger
import okhttp3.OkHttpClient
import java.net.Socket
import java.security.KeyStore
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager

/**
 * Trust for every connection the app makes. Hosts in [SYSTEM_TRUST_DOMAINS] are checked against
 * the system CAs alone; every other host gets the platform trust from network_security_config,
 * which includes user-installed CAs for self-hosted servers.
 */
object PinnedHostTrust {

    private const val TAG = "PinnedHostTrust"

    val SYSTEM_TRUST_DOMAINS: Set<String> = setOf(
        "buildbot.libretro.com",
        "github.com",
        "githubusercontent.com",
        "argosy.dev",
        "retroachievements.org",
        "steampowered.com",
        "steamcommunity.com",
        "steamstatic.com"
    )

    fun isSystemTrustOnly(host: String?): Boolean =
        !host.isNullOrBlank() && SYSTEM_TRUST_DOMAINS.any { domain ->
            host.equals(domain, ignoreCase = true) || host.endsWith(".$domain", ignoreCase = true)
        }

    private val trust: Pair<X509ExtendedTrustManager, SSLSocketFactory>? by lazy {
        try {
            val manager = HostAware(platformTrust(null), platformTrust(systemCaStore()))
            val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(manager), null) }
            manager to context.socketFactory
        } catch (e: Exception) {
            Logger.warn(TAG, "System-only trust unavailable: ${e.message}")
            null
        }
    }

    fun trustManager(): X509ExtendedTrustManager? = trust?.first

    fun OkHttpClient.Builder.withPinnedHostTrust(): OkHttpClient.Builder {
        val (manager, factory) = trust ?: return this
        return sslSocketFactory(factory, manager)
    }

    fun installForUrlConnections() {
        trust?.let { HttpsURLConnection.setDefaultSSLSocketFactory(it.second) }
    }

    private fun systemCaStore(): KeyStore {
        val androidStore = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        val system = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null) }
        for (alias in androidStore.aliases().toList().filter { it.startsWith("system:") }) {
            system.setCertificateEntry(alias, androidStore.getCertificate(alias))
        }
        return system
    }

    private fun platformTrust(store: KeyStore?): X509ExtendedTrustManager =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(store) }
            .trustManagers
            .filterIsInstance<X509ExtendedTrustManager>()
            .first()

    private class HostAware(
        private val platform: X509ExtendedTrustManager,
        private val systemOnly: X509ExtendedTrustManager
    ) : X509ExtendedTrustManager() {

        private fun forHost(host: String?) = if (isSystemTrustOnly(host)) systemOnly else platform

        override fun checkServerTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            socket: Socket?
        ) {
            forHost((socket as? SSLSocket)?.handshakeSession?.peerHost)
                .checkServerTrusted(chain, authType, socket)
        }

        override fun checkServerTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            engine: SSLEngine?
        ) {
            forHost(engine?.handshakeSession?.peerHost ?: engine?.peerHost)
                .checkServerTrusted(chain, authType, engine)
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            platform.checkServerTrusted(chain, authType)
        }

        override fun checkClientTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            socket: Socket?
        ) {
            platform.checkClientTrusted(chain, authType, socket)
        }

        override fun checkClientTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            engine: SSLEngine?
        ) {
            platform.checkClientTrusted(chain, authType, engine)
        }

        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            platform.checkClientTrusted(chain, authType)
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = platform.acceptedIssuers
    }
}
