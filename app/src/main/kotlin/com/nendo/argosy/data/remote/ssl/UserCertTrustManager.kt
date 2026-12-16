package com.nendo.argosy.data.remote.ssl

import com.nendo.argosy.data.remote.ssl.PinnedHostTrust.withPinnedHostTrust
import okhttp3.OkHttpClient
import java.net.Socket
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedTrustManager
import javax.net.ssl.X509TrustManager

object UserCertTrustManager {

    fun OkHttpClient.Builder.withUserCertTrust(
        store: UserCertStore? = null,
        clientCerts: ClientCertStore? = null,
        scope: ClientCertScope = ClientCertScope.ByHost
    ): OkHttpClient.Builder {
        if (store == null && clientCerts == null) return withPinnedHostTrust()
        val platform = PinnedHostTrust.trustManager() ?: return this
        val trustManager = ImportedForUserHosts(platform) { store?.trustManager() }
        if (clientCerts == null) {
            val sslContext = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }
            return sslSocketFactory(sslContext.socketFactory, trustManager)
        }
        val keyManager = ClientCertKeyManager(clientCerts, scope)
        val socketFactory = ClientCertRevisionSocketFactory(clientCerts) {
            SSLContext.getInstance("TLS").apply { init(arrayOf(keyManager), arrayOf(trustManager), null) }
        }
        return addInterceptor(ClientCertPoolReset(socketFactory).application)
            .sslSocketFactory(socketFactory, trustManager)
    }

    fun acceptsImportedCertFor(host: String?): Boolean =
        !host.isNullOrBlank() && !PinnedHostTrust.isSystemTrustOnly(host)

    private class ImportedForUserHosts(
        private val platform: X509ExtendedTrustManager,
        private val imported: () -> X509TrustManager?
    ) : X509ExtendedTrustManager() {

        override fun checkServerTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            socket: Socket?
        ) {
            try {
                platform.checkServerTrusted(chain, authType, socket)
            } catch (rejected: CertificateException) {
                val host = (socket as? SSLSocket)?.handshakeSession?.peerHost
                retryWithImported(chain, authType, host, rejected)
            }
        }

        override fun checkServerTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            engine: SSLEngine?
        ) {
            try {
                platform.checkServerTrusted(chain, authType, engine)
            } catch (rejected: CertificateException) {
                val host = engine?.handshakeSession?.peerHost ?: engine?.peerHost
                retryWithImported(chain, authType, host, rejected)
            }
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

        override fun getAcceptedIssuers(): Array<X509Certificate> =
            platform.acceptedIssuers + imported()?.acceptedIssuers.orEmpty()

        private fun retryWithImported(
            chain: Array<out X509Certificate>?,
            authType: String?,
            host: String?,
            rejected: CertificateException
        ) {
            if (!acceptsImportedCertFor(host)) throw rejected
            val current = imported() ?: throw rejected
            try {
                current.checkServerTrusted(chain, authType)
            } catch (_: CertificateException) {
                throw rejected
            }
        }
    }
}
