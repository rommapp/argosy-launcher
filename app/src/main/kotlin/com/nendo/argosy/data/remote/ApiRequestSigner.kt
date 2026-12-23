package com.nendo.argosy.data.remote

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.URLEncoder
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

data class SignedRequest(
    val deviceToken: String,
    val timestamp: Long,
    val signature: String,
    val fpHash: String
)

/**
 * Signs lookups sent to the Argosy title and cheat databases.
 */
@Singleton
class ApiRequestSigner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * The headers for [query] signed with [secret], or null when this build has no secret.
     */
    fun sign(secret: String, deviceToken: String, query: String): SignedRequest? {
        if (secret.isBlank()) return null
        return signRequest(
            secret = secret,
            deviceToken = deviceToken,
            query = query,
            fpHash = collectFingerprint().hashCode().toString(),
            timestamp = System.currentTimeMillis() / 1000
        )
    }

    private fun collectFingerprint(): String =
        listOf(
            Build.FINGERPRINT,
            Build.MODEL,
            Build.MANUFACTURER,
            Build.BOARD,
            getAndroidId(),
            getPackageSignatureHash()
        ).joinToString("|")

    private fun getAndroidId(): String = try {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
    } catch (e: Exception) {
        ""
    }

    @Suppress("DEPRECATION")
    private fun getPackageSignatureHash(): String = try {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners
        } else {
            context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                .signatures
        }
        signatures?.firstOrNull()?.hashCode()?.toString() ?: ""
    } catch (e: Exception) {
        ""
    }
}

internal fun signRequest(
    secret: String,
    deviceToken: String,
    query: String,
    fpHash: String,
    timestamp: Long
): SignedRequest {
    val payload = "$deviceToken|$timestamp|${URLEncoder.encode(query, "UTF-8")}|$fpHash"
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
    val signature = mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    return SignedRequest(deviceToken, timestamp, signature, fpHash)
}
