package com.nendo.argosy.hardware.vpad

import java.security.MessageDigest

/**
 * The descriptor Android gives an input device: SHA-1 of `:vvvv:pppp:`, then `uniqueId:` and the
 * uniq when set, then `nonce:nnnn` when two devices collide, then, only when vendor and product
 * are both zero, `name:` and the name or else `location:` and the location
 * (frameworks/native `services/inputflinger/reader/EventHub.cpp` `generateDescriptor`).
 */
object InputDescriptor {
    fun of(vendor: Int, product: Int, uniq: String = "", name: String = "", location: String = "", nonce: Int = 0): String {
        val raw = buildString {
            append(":%04x:%04x:".format(vendor, product))
            if (uniq.isNotEmpty()) append("uniqueId:").append(uniq)
            if (nonce != 0) append("nonce:%04x".format(nonce))
            if (vendor == 0 && product == 0) {
                if (name.isNotEmpty()) append("name:").append(name)
                else if (location.isNotEmpty()) append("location:").append(location)
            }
        }
        return MessageDigest.getInstance("SHA-1").digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
}
