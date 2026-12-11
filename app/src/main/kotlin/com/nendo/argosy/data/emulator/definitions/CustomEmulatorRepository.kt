package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.StatePathConfig
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.platform.InstalledAppResolver
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.StoragePathUtils
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject
import javax.inject.Singleton

enum class CreateTemplateFailure {
    CANNOT_CREATE_DIR,
    CANNOT_WRITE_FILE,
    BUILTIN_PACKAGE_CONFLICT,
    VALIDATION_FAILED
}

sealed interface CreateTemplateOutcome {
    data class Success(
        val filePath: String,
        val emulatorDef: EmulatorDef,
        val alreadyExisted: Boolean
    ) : CreateTemplateOutcome

    data class Failure(
        val reason: CreateTemplateFailure,
        val detail: String
    ) : CreateTemplateOutcome
}

@Singleton
class CustomEmulatorRepository @Inject constructor(
    private val fal: FileAccessLayer,
    private val installedAppResolver: InstalledAppResolver
) {
    private val reloadMutex = Mutex()
    @Volatile
    private var definitionSources: Map<String, String> = emptyMap()
    private val _errors = MutableStateFlow<List<DefinitionLoadError>>(emptyList())
    val errors: StateFlow<List<DefinitionLoadError>> = _errors.asStateFlow()

    fun definitionsDirPath(): String =
        "${StoragePathUtils.primaryExternalRoot}/$RELATIVE_DIR"

    /**
     * Scans JSON definition files under `<extStorage>/Argosy/emulators` and publishes the merged
     * user overlay into emulator, save-path, state-path, and Sigil registries.
     */
    suspend fun reload() = withContext(Dispatchers.IO) {
        reloadMutex.withLock {
            val dir = definitionsDirPath()
            if (!fal.exists(dir) || !fal.isDirectory(dir)) {
                clearOverlays()
                _errors.value = emptyList()
                return@withLock
            }

            val entries = runCatching { fal.listFiles(dir) }
                .onFailure { Logger.warn(TAG, "Failed listing custom emulator directory: $dir", it) }
                .getOrNull()
            if (entries == null) {
                Logger.warn(TAG, "Unable to read custom emulator directory: $dir")
                _errors.value = listOf(
                    DefinitionLoadError(
                        fileName = RELATIVE_DIR,
                        code = DefinitionErrorCode.UNREADABLE_DIRECTORY
                    )
                )
                return@withLock
            }

            val jsonFiles = entries
                .filter { it.isFile && it.extension.equals("json", ignoreCase = true) }
                .sortedBy { it.name.lowercase() }

            if (jsonFiles.isEmpty()) {
                clearOverlays()
                _errors.value = emptyList()
                return@withLock
            }

            val parsedFiles = mutableListOf<Pair<String, ParsedDefinitionFile>>()
            val parsedFamilies = mutableListOf<EmulatorFamilyDefinition>()
            val loadErrors = mutableListOf<DefinitionLoadError>()

            for (file in jsonFiles) {
                val bytes = runCatching { fal.readBytes(file.path) }
                    .onFailure { Logger.warn(TAG, "Failed reading custom emulator file ${file.name}", it) }
                    .getOrNull()
                if (bytes == null) {
                    loadErrors += DefinitionLoadError(file.name, DefinitionErrorCode.UNREADABLE_FILE)
                    continue
                }
                val parsed = EmulatorDefinitionLoader.parseFile(file.name, bytes.decodeToString())
                parsedFiles += file.name to parsed
                parsedFamilies += parsed.families
                loadErrors += parsed.errors
            }

            val orderedDefinitions = EmulatorDefinitionLoader.orderDefinitions(parsedFiles)
            val seenSources = mutableMapOf<String, String>()
            for ((fileName, def) in orderedDefinitions) {
                val previous = seenSources.put(def.id, fileName)
                if (previous != null) {
                    Logger.info(TAG, "Custom emulator '${def.id}' from $fileName overrides definition from $previous")
                }
            }

            val (validDefs, collisionErrors) = EmulatorDefinitionLoader.filterAgainstBuiltins(
                definitions = orderedDefinitions,
                isBuiltinId = EmulatorRegistry::isBuiltinId,
                isBuiltinPackage = EmulatorRegistry::isBuiltinPackage
            )
            val allErrors = loadErrors + collisionErrors
            allErrors.forEach { error ->
                val suffix = error.detail?.let { " ($it)" }.orEmpty()
                Logger.warn(TAG, "Custom emulator config error in ${error.fileName}: ${error.code}$suffix")
            }

            publishOverlays(validDefs, parsedFamilies)
            definitionSources = validDefs.mapNotNull { def -> seenSources[def.id]?.let { def.id to it } }.toMap()
            _errors.value = allErrors
        }
    }

    /**
     * Writes a template profile into `<extStorage>/Argosy/emulators/<id>.json` without
     * overwriting an existing file, then reloads overlays.
     */
    suspend fun createTemplate(
        platformSlug: String,
        packageName: String,
        displayName: String
    ): CreateTemplateOutcome = withContext(Dispatchers.IO) {
        if (EmulatorRegistry.isBuiltinPackage(packageName)) {
            return@withContext CreateTemplateOutcome.Failure(
                CreateTemplateFailure.BUILTIN_PACKAGE_CONFLICT,
                packageName
            )
        }
        val dir = definitionsDirPath()
        val canonicalPlatform = PlatformDefinitions.getCanonicalSlug(platformSlug)
        reload()
        val existingForPackage = EmulatorRegistry.getByPackage(packageName)
            ?.takeIf { EmulatorRegistry.isCustom(it.id) }
        if (existingForPackage != null) {
            val existingFile = definitionSources[existingForPackage.id] ?: "${existingForPackage.id}.json"
            val existingPath = "$dir/$existingFile"
            if (canonicalPlatform in existingForPackage.supportedPlatforms) {
                return@withContext CreateTemplateOutcome.Success(
                    filePath = existingPath,
                    emulatorDef = existingForPackage,
                    alreadyExisted = true
                )
            }
            val existingBytes = runCatching { fal.readBytes(existingPath) }
                .onFailure { e ->
                    Logger.warn(TAG, "Failed to read custom emulator definition $existingPath", e)
                }
                .getOrNull()
                ?: return@withContext CreateTemplateOutcome.Failure(
                    CreateTemplateFailure.CANNOT_WRITE_FILE,
                    existingPath
                )
            val updatedJson = EmulatorTemplateGenerator.addPlatformToJson(
                existingJson = existingBytes.toString(Charsets.UTF_8),
                emulatorId = existingForPackage.id,
                platformSlug = canonicalPlatform
            ) ?: return@withContext CreateTemplateOutcome.Failure(
                CreateTemplateFailure.VALIDATION_FAILED,
                existingFile
            )
            val wrote = replaceDefinitionFile(fal, existingPath, updatedJson.toByteArray(Charsets.UTF_8))
            if (!wrote) {
                return@withContext CreateTemplateOutcome.Failure(
                    CreateTemplateFailure.CANNOT_WRITE_FILE,
                    existingPath
                )
            }
            reload()
            val updatedDef = EmulatorRegistry.getById(existingForPackage.id)
                ?.takeIf {
                    EmulatorRegistry.isCustom(it.id) &&
                        it.packageName == packageName &&
                        canonicalPlatform in it.supportedPlatforms
                }
                ?: run {
                    replaceDefinitionFile(fal, existingPath, existingBytes)
                    reload()
                    return@withContext CreateTemplateOutcome.Failure(
                        CreateTemplateFailure.VALIDATION_FAILED,
                        existingFile
                    )
                }
            return@withContext CreateTemplateOutcome.Success(
                filePath = existingPath,
                emulatorDef = updatedDef,
                alreadyExisted = true
            )
        }

        if (!fal.exists(dir) && !fal.mkdirs(dir)) {
            return@withContext CreateTemplateOutcome.Failure(CreateTemplateFailure.CANNOT_CREATE_DIR, dir)
        }

        val uniqueViewActivity = installedAppResolver.resolveUniqueViewActivity(packageName, platformSlug)
        val template = EmulatorTemplateGenerator.generate(
            platformSlug = platformSlug,
            packageName = packageName,
            displayName = displayName,
            uniqueViewActivity = uniqueViewActivity
        )
        val targetPath = "$dir/${template.fileName}"
        val alreadyExisted = fal.exists(targetPath)
        if (!alreadyExisted) {
            val wrote = fal.writeBytes(targetPath, template.json.toByteArray(Charsets.UTF_8))
            if (!wrote) {
                return@withContext CreateTemplateOutcome.Failure(CreateTemplateFailure.CANNOT_WRITE_FILE, targetPath)
            }
        }

        reload()
        val def = EmulatorRegistry.getById(template.id)
            ?.takeIf { EmulatorRegistry.isCustom(it.id) && it.packageName == packageName }
            ?: run {
                if (!alreadyExisted) {
                    fal.delete(targetPath)
                    reload()
                }
                return@withContext CreateTemplateOutcome.Failure(
                    CreateTemplateFailure.VALIDATION_FAILED,
                    template.fileName
                )
            }

        CreateTemplateOutcome.Success(
            filePath = targetPath,
            emulatorDef = def,
            alreadyExisted = alreadyExisted
        )
    }

    private fun publishOverlays(
        definitions: List<EmulatorDefinition>,
        explicitFamilies: List<EmulatorFamilyDefinition>
    ) {
        val emulatorDefs = definitions.map { it.toEmulatorDef() }
        val derivedFamilies = definitions.mapNotNull { it.toEmulatorFamilyOrNull() }
        val allFamilies = explicitFamilies.map { it.toEmulatorFamily() } + derivedFamilies
        val overriddenIds = definitions.map { it.id }.toSet()

        val saveConfigs = linkedMapOf<String, SavePathConfig>()
        val savePackages = linkedMapOf<String, String>()
        val savePackagePatterns = mutableListOf<Pair<String, String>>()
        val saveConfigPackages = linkedMapOf<String, String>()
        val sigilLayouts = linkedMapOf<Pair<String, String>, String>()
        val stateConfigs = linkedMapOf<String, StatePathConfig>()

        for (def in definitions) {
            val mappings = def.toSaveMappings()
            if (mappings.isNotEmpty()) {
                savePackages[def.packageName] = def.id
                def.packagePatterns.forEach { pattern -> savePackagePatterns += pattern to def.id }
                for (mapping in mappings) {
                    saveConfigs[mapping.configKey] = mapping.config
                    saveConfigPackages[mapping.configKey] = def.packageName
                    mapping.sigilLayout?.let { layout ->
                        for (slug in mapping.platformSlugs) {
                            val keySlug = if (slug == "n3ds") "3ds" else slug
                            sigilLayouts[keySlug to mapping.configKey] = layout
                            sigilLayouts[keySlug to def.id] = layout
                        }
                    }
                }
            }
            def.toStatePathConfig()?.let { stateConfigs[def.id] = it }
        }

        EmulatorRegistry.setUserOverlay(emulatorDefs, allFamilies)
        SavePathRegistry.setUserOverlay(saveConfigs, savePackages, savePackagePatterns, saveConfigPackages, overriddenIds)
        StatePathRegistry.setUserOverlay(stateConfigs, overriddenIds)
        SigilSaveHandler.setCustomLayouts(sigilLayouts, overriddenIds)
    }

    private fun clearOverlays() {
        definitionSources = emptyMap()
        EmulatorRegistry.clearUserOverlay()
        SavePathRegistry.clearUserOverlay()
        StatePathRegistry.clearUserOverlay()
        SigilSaveHandler.clearCustomLayouts()
    }

    companion object {
        private const val TAG = "CustomEmulatorRepository"
        const val RELATIVE_DIR = "Argosy/emulators"
    }
}

internal fun replaceDefinitionFile(fal: FileAccessLayer, path: String, bytes: ByteArray): Boolean {
    val tempPath = "$path.writing"
    if (!fal.writeBytes(tempPath, bytes) || fal.length(tempPath) != bytes.size.toLong()) {
        fal.delete(tempPath)
        return false
    }
    val replaced = try {
        Files.move(
            File(tempPath).toPath(),
            File(path).toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING
        )
        true
    } catch (e: Exception) {
        Logger.warn("CustomEmulatorRepository", "Failed to replace custom emulator definition $path", e)
        false
    }
    if (!replaced) fal.delete(tempPath)
    return replaced
}
