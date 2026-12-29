package com.nendo.argosy.core.input.pads

/**
 * Controller ids of Joy-Cons. A half has the id any pad has, `vendor:product:descriptor`. A pair
 * has one id of the same form, with the product id of Nintendo's own combined pad and both
 * descriptors, left first, so everything saved by controller id keeps a pair as one controller.
 */
object JoyConIds {
    const val VENDOR_ID = 0x057e
    const val PAIR_PRODUCT_ID = 0x200e
    const val PAIR_NAME = "Nintendo Switch Joy-Con Pair"

    private const val PAIR_PREFIX = "$VENDOR_ID:$PAIR_PRODUCT_ID:"
    private const val HALF_SEPARATOR = '+'

    fun sideOf(vendorId: Int, productId: Int): JoyConSide? =
        if (vendorId == VENDOR_ID) JoyConSide.entries.firstOrNull { it.productId == productId } else null

    fun sideOf(controllerId: String): JoyConSide? =
        JoyConSide.entries.firstOrNull { controllerId.startsWith(halfPrefix(it)) }

    fun pairOf(leftId: String, rightId: String): String =
        PAIR_PREFIX + leftId.removePrefix(halfPrefix(JoyConSide.LEFT)) + HALF_SEPARATOR +
            rightId.removePrefix(halfPrefix(JoyConSide.RIGHT))

    fun isPair(controllerId: String): Boolean =
        controllerId.startsWith(PAIR_PREFIX) && HALF_SEPARATOR in controllerId

    /**
     * A half's own name. Android joins a half and its motion sensor into one device, which carries
     * the name of whichever the kernel registered first.
     */
    fun padName(deviceName: String?): String? = deviceName?.removeSuffix(" (IMU)")?.removeSuffix(" IMU")

    fun isJoyCon(controllerId: String): Boolean = isPair(controllerId) || sideOf(controllerId) != null

    /**
     * The ids of the pads a player holds under [controllerId]: both halves of a pair, left first,
     * else the id itself.
     */
    fun padsOf(controllerId: String): List<String> {
        if (!isPair(controllerId)) return listOf(controllerId)
        val (left, right) = controllerId.removePrefix(PAIR_PREFIX).split(HALF_SEPARATOR, limit = 2)
        return listOf(halfPrefix(JoyConSide.LEFT) + left, halfPrefix(JoyConSide.RIGHT) + right)
    }

    /**
     * The input descriptors behind a controller's [descriptor]: both halves' of a pair, left first.
     */
    fun descriptorsOf(descriptor: String): List<String> = descriptor.split(HALF_SEPARATOR, limit = 2)

    fun padsOf(controllerIds: Collection<String>): Set<String> = controllerIds.flatMapTo(mutableSetOf(), ::padsOf)

    fun sharesPad(controllerId: String, other: String): Boolean = padsOf(other).any { it in padsOf(controllerId) }

    /**
     * The [connected] pads as controllers once [seated] hold their seats: both halves of a seated
     * pair count as that pair.
     */
    fun asSeated(connected: Set<String>, seated: Collection<String>): Set<String> =
        padsOf(connected) - padsOf(seated) + seated

    private fun halfPrefix(side: JoyConSide): String = "$VENDOR_ID:${side.productId}:"
}
