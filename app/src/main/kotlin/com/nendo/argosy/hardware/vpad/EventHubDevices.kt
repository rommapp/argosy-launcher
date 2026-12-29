package com.nendo.argosy.hardware.vpad

/**
 * One device from the `Event Hub State` section of `dumpsys input`.
 */
data class EventHubDevice(
    val name: String,
    val path: String,
    val descriptor: String,
    val controllerNumber: Int,
    val keyLayoutFile: String,
    val vendor: Int? = null,
    val product: Int? = null
) {
    /**
     * Whether this is still the device behind [node], whose path another pad may have had before.
     */
    fun describes(node: NodeFacts): Boolean =
        name == node.name && (vendor ?: node.vendor) == node.vendor && (product ?: node.product) == node.product
}

object EventHubDevices {
    private val DEVICE_HEADER = Regex("""^ {4}-?\d+: (.*)$""")
    private val FIELD = Regex("""^ {6}(\w+): ?(.*)$""")

    private fun idOf(field: String, identifier: String?): Int? =
        identifier?.let { Regex("$field=0x([0-9a-fA-F]+)").find(it) }?.groupValues?.get(1)?.toInt(16)

    fun parse(dump: List<String>): List<EventHubDevice> {
        val start = dump.indexOfFirst { it.trim() == "Event Hub State:" }
        if (start < 0) return emptyList()
        val devices = mutableListOf<EventHubDevice>()
        var name: String? = null
        var fields = mutableMapOf<String, String>()
        fun flush() {
            val current = name ?: return
            val path = fields["Path"] ?: return
            devices += EventHubDevice(
                name = current,
                path = path,
                descriptor = fields["Descriptor"].orEmpty(),
                controllerNumber = fields["ControllerNumber"]?.toIntOrNull() ?: 0,
                keyLayoutFile = fields["KeyLayoutFile"].orEmpty(),
                vendor = idOf("vendor", fields["Identifier"]),
                product = idOf("product", fields["Identifier"])
            )
        }
        for (line in dump.drop(start + 1)) {
            if (line.isNotEmpty() && !line.startsWith("  ")) break
            val header = DEVICE_HEADER.find(line)
            if (header != null) {
                flush()
                name = header.groupValues[1]
                fields = mutableMapOf()
                continue
            }
            FIELD.find(line)?.let { fields[it.groupValues[1]] = it.groupValues[2].trim() }
        }
        flush()
        return devices
    }
}
