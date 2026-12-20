package com.nendo.argosy.hardware.vpad

/**
 * One device from the `Event Hub State` section of `dumpsys input`.
 */
data class EventHubDevice(
    val name: String,
    val path: String,
    val descriptor: String,
    val controllerNumber: Int,
    val keyLayoutFile: String
)

object EventHubDevices {
    private val DEVICE_HEADER = Regex("""^ {4}-?\d+: (.*)$""")
    private val FIELD = Regex("""^ {6}(\w+): ?(.*)$""")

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
                keyLayoutFile = fields["KeyLayoutFile"].orEmpty()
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
