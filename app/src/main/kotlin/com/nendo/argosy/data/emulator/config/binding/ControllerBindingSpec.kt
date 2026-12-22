package com.nendo.argosy.data.emulator.config.binding

import com.nendo.argosy.data.emulator.EmulatorRegistry

/**
 * What a binding does with a config file it needs that does not exist yet: write a file holding
 * only its own keys ([CREATE_MINIMAL]), or wait until the emulator has written its own file on a
 * first exit ([BIND_AFTER_FIRST_EXIT]).
 */
enum class MissingFilePolicy { CREATE_MINIMAL, BIND_AFTER_FIRST_EXIT }

internal interface BindingFormat {
    fun parse(text: String): Map<String, String>
    fun normalize(value: String): String
    fun set(text: String, values: Map<String, String?>): String
    fun render(values: Map<String, String>): String
}

internal object RetroArchFormat : BindingFormat {
    override fun parse(text: String): Map<String, String> = RetroArchCfg.parse(text)
    override fun normalize(value: String): String = RetroArchCfg.normalize(value)
    override fun set(text: String, values: Map<String, String?>): String = RetroArchCfg.set(text, values)
    override fun render(values: Map<String, String>): String = RetroArchCfg.render(values)
}

internal data class FileKeys(
    val path: String,
    val current: String?,
    val values: Map<String, String?>,
    val onMissing: MissingFilePolicy,
    val mode: String
)

internal sealed interface BindingPlan {
    data class Ready(val files: List<FileKeys>) : BindingPlan
    data class Blocked(val reason: BindingFailure) : BindingPlan
}

/**
 * A user setting the binding overrides: [keys] in the file at [path].
 */
data class Neutralised(val path: String, val keys: List<String>)

internal interface ControllerBindingSpec {
    val emulatorIds: Set<String>
    val format: BindingFormat
    fun plan(files: BindingFiles, packageName: String): BindingPlan
    fun neutralised(plan: BindingPlan.Ready): List<Neutralised>
}

internal object ControllerBindingSpecs {
    private val ALL: List<ControllerBindingSpec> = listOf(RetroArchBindingSpec)

    fun forEmulator(emulatorId: String): ControllerBindingSpec? = ALL.firstOrNull { emulatorId in it.emulatorIds }

    fun forPackage(packageName: String): ControllerBindingSpec? = ALL.firstOrNull { spec ->
        spec.emulatorIds.any { EmulatorRegistry.getById(it)?.packageName == packageName }
    }
}
