package com.nendo.argosy.data.security

class FakeSecretCipher(var hasKey: Boolean = true) : SecretCipher {
    var readable = true
    var decryptions = 0
        private set
    private var salt = 0

    override fun prepare(): Boolean = hasKey

    override fun encrypt(plain: String): String? =
        if (hasKey) "${salt++}/${plain.reversed()}" else null

    override fun decrypt(encrypted: String): String {
        decryptions++
        check(readable) { "key unavailable" }
        return encrypted.substringAfter('/').reversed()
    }
}
