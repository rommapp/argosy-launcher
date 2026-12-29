package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.hardware.pad.NsoPadModel
import java.io.File

/**
 * One entry of `/proc/bus/input/devices`, which lists a device even when its [path] under
 * `/dev/input` is gone.
 */
data class KernelInput(val name: String, val vendor: Int, val product: Int, val uniq: String, val path: String)

/**
 * The pads a handheld's own key mapper holds. It takes over one external pad, removes its node from
 * `/dev/input` and republishes it under the handheld's pad ids, with the pad's name.
 */
object MapperCopies {
    private const val DEVICES = "/proc/bus/input/devices"
    private const val SYSFS = "/sys/class/input"
    private val IDS = Regex("""Vendor=([0-9a-fA-F]{4}) Product=([0-9a-fA-F]{4})""")
    private val NAME = Regex("""^N: Name="(.*)"$""")
    private val EVENT = Regex("""\bevent\d+\b""")

    fun kernelInputs(): List<KernelInput> = runCatching { parse(File(DEVICES).readText()) }.getOrDefault(emptyList())

    /**
     * Whether the kernel still has the device behind [path], listed in `/dev/input` or not.
     */
    fun isAlive(path: String): Boolean = File(SYSFS, path.substringAfterLast('/')).exists()

    fun parse(text: String): List<KernelInput> = text.split("\n\n").mapNotNull { block ->
        val lines = block.lines().map(String::trim)
        val ids = lines.firstNotNullOfOrNull { line -> line.takeIf { it.startsWith("I:") }?.let(IDS::find) } ?: return@mapNotNull null
        val name = lines.firstNotNullOfOrNull(NAME::find)?.groupValues?.get(1) ?: return@mapNotNull null
        val event = lines.firstOrNull { it.startsWith("H:") }?.let(EVENT::find)?.value ?: return@mapNotNull null
        KernelInput(
            name = name,
            vendor = ids.groupValues[1].toInt(16),
            product = ids.groupValues[2].toInt(16),
            uniq = lines.firstOrNull { it.startsWith("U: Uniq=") }?.removePrefix("U: Uniq=").orEmpty(),
            path = "/dev/input/$event"
        )
    }

    /**
     * The pad the mapper's copy named [copyName] stands for: one of that name whose node is neither
     * [present] nor [read] already. Null for a copy of Argosy's own pads, for an NSO pad, which is
     * read another way, and while the real node can be read.
     */
    fun originalOf(copyName: String, inputs: List<KernelInput>, present: Set<String>, read: Set<String>): KernelInput? {
        if (copyName.startsWith(VirtualPadLayout.NAME_PREFIX) || copyName == VirtualPadLayout.KEYS_NAME) return null
        return inputs.firstOrNull { input ->
            input.name == copyName && input.path !in present && input.path !in read &&
                input.vendor != VirtualPadLayout.VENDOR_ID &&
                !ControllerDetector.isMapperId(input.vendor, input.product) &&
                (input.vendor != NsoPadModel.VENDOR_ID || NsoPadModel.forProduct(input.product) == null)
        }
    }
}
