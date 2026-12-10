package com.nendo.argosy.libretro.shader

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.ListReorder
import com.nendo.argosy.ui.components.ReorderStep
import com.nendo.argosy.ui.components.TEXT_ENTRY_CANCEL_BUTTON
import com.nendo.argosy.ui.components.TextEntryRow
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.screens.settings.LibraryCategory
import com.nendo.argosy.ui.screens.settings.ShaderImportError
import com.nendo.argosy.ui.screens.settings.ShaderParamDef
import com.nendo.argosy.ui.screens.settings.ShaderPickerAction
import com.nendo.argosy.ui.screens.settings.ShaderPickerRow
import com.nendo.argosy.ui.screens.settings.ShaderRemoteStatus
import com.nendo.argosy.ui.screens.settings.ShaderSourceEntryState
import com.nendo.argosy.ui.screens.settings.ShaderSourceRemovalState
import com.nendo.argosy.ui.screens.settings.ShaderStackEntry
import com.nendo.argosy.ui.screens.settings.ShaderStackState
import com.swordfish.libretrodroid.ShaderConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Owns the shader chain editor and its picker for one host screen. [canImportFiles] is false on a
 * host that cannot show the file browser, which hides the picker's Import file row.
 */
class ShaderChainManager(
    private val shaderRegistry: ShaderRegistry,
    private val shaderDownloader: ShaderDownloader,
    private val previewRenderer: ShaderPreviewRenderer,
    private val scope: CoroutineScope,
    private val previewInputProvider: suspend () -> Bitmap?,
    private val sourceStore: ShaderSourceStore,
    private val canImportFiles: Boolean,
    private val onChainChanged: ((ShaderChainConfig) -> Unit)? = null
) {
    companion object {
        private const val TAG = "ShaderChainManager"
        private const val PREVIEW_SIM_HEIGHT = 224
        private const val PREVIEW_UPSCALE = 3
        private const val PREVIEW_NATIVE_MAX_HEIGHT = 480
        private const val SOURCE_ENTRY_BUTTONS = 2
        private const val REMOVAL_BUTTONS = 2
        private const val REMOVAL_CONFIRM_BUTTON = 1

        /**
         * The size the preview feeds the chain: a captured frame at or below 480 lines keeps its
         * own resolution, as the game feeds it; anything larger is scaled to 224 lines.
         */
        fun previewInputSize(width: Int, height: Int): Pair<Int, Int> {
            if (width <= 0 || height <= 0) return 1 to 1
            if (height <= PREVIEW_NATIVE_MAX_HEIGHT) return width to height
            val scaledWidth = (PREVIEW_SIM_HEIGHT * width.toFloat() / height).toInt().coerceAtLeast(1)
            return scaledWidth to PREVIEW_SIM_HEIGHT
        }
    }

    var shaderStack by mutableStateOf(ShaderStackState())
        private set

    var previewBitmap by mutableStateOf<ImageBitmap?>(null)
        private set

    private var previewJob: Job? = null
    private var paramsJob: Job? = null
    private val libraries = mutableMapOf<String, ShaderLibrary>()

    val pickerInputHandler: InputHandler = ShaderPickerInputHandler(this)

    fun getShaderRegistry(): ShaderRegistry = shaderRegistry

    fun loadChain(chainJson: String) {
        shaderRegistry.ensureDirectoriesExist()
        val chain = ShaderChainConfig.fromJson(chainJson)
        val entries = chain.entries.map { entry ->
            val displayName = shaderRegistry.findById(entry.shaderId)?.displayName
                ?: entry.shaderId.removePrefix("custom:").replace('-', ' ')
                    .split(' ').joinToString(" ") {
                        it.replaceFirstChar { c -> c.uppercase() }
                    }
            ShaderStackEntry(
                shaderId = entry.shaderId,
                displayName = displayName,
                params = entry.params
            )
        }
        shaderStack = shaderStack.copy(
            entries = entries,
            selectedIndex = 0,
            paramFocusIndex = 0,
            reorder = null
        )
        loadParamsForSelectedShader()
        syncPreInstalls()
        renderPreview()
    }

    fun getChainConfig(): ShaderChainConfig = ShaderChainConfig(
        entries = shaderStack.entries.map { entry ->
            ShaderChainConfig.Entry(
                shaderId = entry.shaderId,
                params = entry.params
            )
        }
    )

    fun addShaderToStack(shaderId: String, displayName: String) {
        val newEntries = shaderStack.entries + ShaderStackEntry(shaderId, displayName)
        shaderStack = shaderStack.copy(
            entries = newEntries,
            selectedIndex = newEntries.size - 1,
            paramFocusIndex = 0,
            showShaderPicker = false
        )
        loadParamsForSelectedShader()
        notifyChainChanged()
        renderPreview()
    }

    fun removeShaderFromStack() {
        if (shaderStack.entries.isEmpty()) return
        val newEntries = shaderStack.entries.toMutableList().apply {
            removeAt(shaderStack.selectedIndex)
        }
        val newIndex = shaderStack.selectedIndex
            .coerceAtMost((newEntries.size - 1).coerceAtLeast(0))
        shaderStack = shaderStack.copy(
            entries = newEntries,
            selectedIndex = newIndex,
            paramFocusIndex = 0
        )
        loadParamsForSelectedShader()
        notifyChainChanged()
        renderPreview()
    }

    fun liftShader() {
        if (shaderStack.isReordering) return
        val reorder = ListReorder.lift(shaderStack.entries, shaderStack.selectedIndex) ?: return
        shaderStack = shaderStack.copy(reorder = reorder)
    }

    fun moveHeldShader(delta: Int): Boolean {
        val reorder = shaderStack.reorder ?: return false
        return applyShaderStep(reorder.moveBy(shaderStack.entries, delta))
    }

    fun moveHeldShaderTo(index: Int): Boolean {
        val reorder = shaderStack.reorder ?: return false
        return applyShaderStep(reorder.moveTo(shaderStack.entries, index))
    }

    fun dropShader() {
        val reorder = shaderStack.reorder ?: return
        val changed = reorder.changedOrder(shaderStack.entries) != null
        shaderStack = shaderStack.copy(reorder = null)
        if (changed) notifyChainChanged()
    }

    fun cancelShaderLift() {
        val reorder = shaderStack.reorder ?: return
        val changed = reorder.changedOrder(shaderStack.entries) != null
        shaderStack = shaderStack.copy(
            entries = reorder.backup,
            selectedIndex = reorder.originIndex,
            reorder = null
        )
        if (changed) debouncedRenderPreview()
    }

    private fun applyShaderStep(step: ReorderStep<ShaderStackEntry>): Boolean {
        if (!step.moved) return false
        shaderStack = shaderStack.copy(
            entries = step.items,
            selectedIndex = step.reorder.heldIndex,
            reorder = step.reorder
        )
        debouncedRenderPreview()
        return true
    }

    fun selectShaderInStack(index: Int) {
        if (index < 0 || index >= shaderStack.entries.size) return
        if (index == shaderStack.selectedIndex) return
        shaderStack = shaderStack.copy(
            selectedIndex = index,
            paramFocusIndex = 0
        )
        loadParamsForSelectedShader()
    }

    fun cycleShaderTab(direction: Int) {
        if (shaderStack.entries.isEmpty()) return
        val newIndex = (shaderStack.selectedIndex + direction).let {
            when {
                it < 0 -> shaderStack.entries.size - 1
                it >= shaderStack.entries.size -> 0
                else -> it
            }
        }
        selectShaderInStack(newIndex)
    }

    fun moveShaderParamFocus(delta: Int) {
        if (shaderStack.selectedShaderParams.isEmpty()) return
        val newIndex = (shaderStack.paramFocusIndex + delta)
            .coerceIn(0, shaderStack.maxParamFocusIndex)
        shaderStack = shaderStack.copy(paramFocusIndex = newIndex)
    }

    fun adjustShaderParam(direction: Int) {
        val entry = shaderStack.selectedEntry ?: return
        val paramDef = shaderStack.selectedShaderParams
            .getOrNull(shaderStack.paramFocusIndex) ?: return

        val currentValue = entry.params[paramDef.name]?.toFloatOrNull()
            ?: paramDef.initial
        val newValue = (currentValue + direction * paramDef.step)
            .coerceIn(paramDef.min, paramDef.max)
        val roundedValue = (Math.round(newValue / paramDef.step) * paramDef.step)
            .coerceIn(paramDef.min, paramDef.max)

        val newParams = entry.params + (paramDef.name to roundedValue.toString())
        val newEntry = entry.copy(params = newParams)
        val newEntries = shaderStack.entries.toMutableList().apply {
            set(shaderStack.selectedIndex, newEntry)
        }
        shaderStack = shaderStack.copy(entries = newEntries)
        notifyChainChanged()
        debouncedRenderPreview()
    }

    fun resetShaderParam() {
        val entry = shaderStack.selectedEntry ?: return
        val paramDef = shaderStack.selectedShaderParams
            .getOrNull(shaderStack.paramFocusIndex) ?: return

        val newParams = entry.params + (paramDef.name to paramDef.initial.toString())
        val newEntry = entry.copy(params = newParams)
        val newEntries = shaderStack.entries.toMutableList().apply {
            set(shaderStack.selectedIndex, newEntry)
        }
        shaderStack = shaderStack.copy(entries = newEntries)
        notifyChainChanged()
        debouncedRenderPreview()
    }

    fun showShaderPicker() {
        shaderStack = shaderStack.copy(
            showShaderPicker = true,
            shaderPickerFocusIndex = 0,
            shaderPickerCategory = null,
            shaderPickerCategoryFocusIndex = 0,
            failedShaderId = null,
            importError = null
        )
        refreshPickerSources()
    }

    fun dismissShaderPicker() {
        shaderStack = shaderStack.copy(
            showShaderPicker = false,
            shaderPickerCategory = null,
            sourceEntry = null,
            sourceRemoval = null,
            showImportBrowser = false
        )
    }

    /**
     * Back inside the picker: leaves an open library category for the category list, focused on
     * the category it came from, or closes the picker from the top level.
     */
    fun navigateBackInShaderPicker() {
        if (shaderStack.shaderPickerCategory == null) {
            dismissShaderPicker()
            return
        }
        shaderStack = shaderStack.copy(
            shaderPickerCategory = null,
            shaderPickerFocusIndex = shaderStack.shaderPickerCategoryFocusIndex,
            failedShaderId = null
        )
    }

    fun setShaderPickerFocusIndex(index: Int) {
        shaderStack = shaderStack.copy(shaderPickerFocusIndex = index)
    }

    /**
     * Touch on a picker row: a tap on an unfocused row focuses it, a tap on the focused row
     * confirms it like A does.
     */
    fun tapShaderPickerItem(index: Int) {
        if (index == shaderStack.shaderPickerFocusIndex) {
            confirmShaderPickerSelection()
        } else {
            setShaderPickerFocusIndex(index)
        }
    }

    /**
     * The focusable rows of the picker level on screen, in focus order. The top level holds local
     * shaders grouped by category, one row per libretro library category, one row per user
     * source, and the add and import actions; an open category holds its presets. Source presets
     * that are installed stay in their category.
     */
    fun pickerRows(): List<ShaderPickerRow> {
        val remote = shaderStack.remotePresets
        val category = shaderStack.shaderPickerCategory
        if (category != null) {
            return ShaderPickerCatalog.categoryPresets(remote, category).map { ShaderPickerRow.Shader(it) }
        }
        val remoteIds = remote.mapTo(HashSet()) { it.id }
        val local = shaderRegistry.getShadersForPicker().filter { it.id !in remoteIds }
        val installed = pickerInstalledIds()
        return ShaderPickerCatalog.topLevelRows(
            local = local,
            libraryCategories = ShaderPickerCatalog.libraryCategories(remote, installed),
            sourceCategories = ShaderPickerCatalog.sourceCategories(
                shaderStack.shaderSources,
                remote,
                installed,
                shaderStack.sourceStatuses
            ),
            actions = listOfNotNull(
                ShaderPickerAction.ADD_GITHUB_SOURCE,
                ShaderPickerAction.IMPORT_FILE.takeIf { canImportFiles }
            )
        )
    }

    /**
     * Ids the picker shows as installed: downloaded catalog shaders and every file under the
     * custom folder, library downloads included.
     */
    fun pickerInstalledIds(): Set<String> =
        shaderRegistry.getInstalledIds() + shaderRegistry.getCustomShaders().map { it.id }

    fun moveShaderPickerFocus(delta: Int) {
        val maxIndex = (pickerRows().size - 1)
            .coerceAtLeast(0)
        val newIndex = (shaderStack.shaderPickerFocusIndex + delta)
            .coerceIn(0, maxIndex)
        shaderStack = shaderStack.copy(shaderPickerFocusIndex = newIndex)
    }

    fun jumpShaderPickerSection(direction: Int) {
        val sectionStarts = ShaderPickerCatalog.sectionStarts(pickerRows())
        if (sectionStarts.isEmpty()) return

        val currentIndex = shaderStack.shaderPickerFocusIndex
        val targetIndex = if (direction < 0) {
            sectionStarts.lastOrNull { it < currentIndex } ?: sectionStarts.first()
        } else {
            sectionStarts.firstOrNull { it > currentIndex } ?: sectionStarts.last()
        }
        shaderStack = shaderStack.copy(shaderPickerFocusIndex = targetIndex)
    }

    fun confirmShaderPickerSelection() {
        if (shaderStack.downloadingShaderId != null) return
        val row = pickerRows().getOrNull(shaderStack.shaderPickerFocusIndex) ?: return
        val entry = when (row) {
            is ShaderPickerRow.Category -> {
                openCategory(row.category)
                return
            }
            is ShaderPickerRow.Action -> {
                when (row.action) {
                    ShaderPickerAction.ADD_GITHUB_SOURCE -> openSourceEntry()
                    ShaderPickerAction.IMPORT_FILE -> openImportBrowser()
                }
                return
            }
            is ShaderPickerRow.Shader -> row.entry
        }

        when {
            shaderRegistry.isInstalled(entry) -> addShaderToStack(entry.id, entry.displayName)
            entry.source == ShaderRegistry.Source.REMOTE -> downloadAndAddPreset(entry)
            else -> downloadAndAddShader(entry)
        }
    }

    fun renderPreview() {
        previewJob?.cancel()
        previewJob = scope.launch(Dispatchers.Default) {
            val chain = getChainConfig()
            val sourceBitmap = previewInputProvider()
            if (sourceBitmap == null) {
                withContext(Dispatchers.Main) { previewBitmap = null }
                return@launch
            }

            if (chain.entries.isEmpty()) {
                val imageBitmap = sourceBitmap.asImageBitmap()
                withContext(Dispatchers.Main) { previewBitmap = imageBitmap }
                return@launch
            }

            val shaderConfig = withContext(Dispatchers.IO) { shaderRegistry.resolveChain(chain) }

            val result = if (shaderConfig is ShaderConfig.Custom) {
                val (simWidth, simHeight) = previewInputSize(sourceBitmap.width, sourceBitmap.height)
                val inputBitmap = Bitmap.createScaledBitmap(
                    sourceBitmap, simWidth, simHeight, true
                )
                if (inputBitmap !== sourceBitmap) sourceBitmap.recycle()

                val outputWidth = simWidth * PREVIEW_UPSCALE
                val outputHeight = simHeight * PREVIEW_UPSCALE
                val rendered = previewRenderer.render(
                    inputBitmap = inputBitmap,
                    shaderConfig = shaderConfig,
                    outputWidth = outputWidth,
                    outputHeight = outputHeight
                )
                inputBitmap.recycle()
                rendered
            } else {
                Log.w(TAG, "Preview: no pass of the chain could be loaded")
                sourceBitmap
            }

            val imageBitmap = result?.asImageBitmap()
            withContext(Dispatchers.Main) { previewBitmap = imageBitmap }
        }
    }

    fun debouncedRenderPreview() {
        previewJob?.cancel()
        previewJob = scope.launch {
            delay(150)
            renderPreview()
        }
    }

    fun destroy() {
        previewJob?.cancel()
        previewRenderer.destroy()
    }

    private fun syncPreInstalls() {
        if (shaderStack.preInstallsSynced) return
        scope.launch {
            val result = shaderDownloader.syncPreInstalls(shaderRegistry)
            shaderStack = shaderStack.copy(preInstallsSynced = true)
            if (result.downloaded > 0) {
                shaderRegistry.invalidateInstalledCache()
            }
        }
    }

    private fun downloadAndAddShader(entry: ShaderRegistry.ShaderEntry) {
        shaderStack = shaderStack.copy(downloadingShaderId = entry.id, failedShaderId = null)
        scope.launch {
            val result = shaderDownloader.downloadShader(entry)
            finishDownload(entry, result.exceptionOrNull())
        }
    }

    private fun downloadAndAddPreset(entry: ShaderRegistry.ShaderEntry) {
        val source = sourceFor(entry.sourceKey) ?: return
        shaderStack = shaderStack.copy(downloadingShaderId = entry.id, failedShaderId = null)
        scope.launch {
            val result = shaderDownloader.downloadPreset(
                source = source,
                repoPath = entry.githubPath,
                targetRoot = shaderRegistry.getSourceDir(source),
                library = libraries[source.key]
            )
            finishDownload(entry, result.exceptionOrNull())
        }
    }

    private fun sourceFor(key: String?): ShaderSource? = when (key) {
        null -> null
        ShaderSource.LIBRETRO.key -> ShaderSource.LIBRETRO
        else -> shaderStack.shaderSources.firstOrNull { it.key == key }
    }

    private fun openCategory(category: LibraryCategory) {
        when {
            category.isUserSource && category.status == ShaderRemoteStatus.FAILED ->
                sourceFor(category.sourceKey)?.let { loadSource(it) }
            category.status != ShaderRemoteStatus.READY || category.presetCount == 0 -> Unit
            else -> shaderStack = shaderStack.copy(
                shaderPickerCategory = category.key,
                shaderPickerCategoryFocusIndex = shaderStack.shaderPickerFocusIndex,
                shaderPickerFocusIndex = 0,
                failedShaderId = null
            )
        }
    }

    fun openSourceEntry() {
        shaderStack = shaderStack.copy(sourceEntry = ShaderSourceEntryState())
    }

    fun updateSourceDraft(text: String) {
        val entry = shaderStack.sourceEntry ?: return
        shaderStack = shaderStack.copy(sourceEntry = entry.copy(draft = text, errorRes = null))
    }

    fun moveSourceEntryRow(row: TextEntryRow) {
        val entry = shaderStack.sourceEntry ?: return
        shaderStack = shaderStack.copy(sourceEntry = entry.copy(focus = entry.focus.copy(row = row)))
    }

    fun moveSourceEntryButton(delta: Int) {
        val entry = shaderStack.sourceEntry ?: return
        if (entry.focus.row != TextEntryRow.BUTTONS) return
        val buttonIndex = (entry.focus.buttonIndex + delta).mod(SOURCE_ENTRY_BUTTONS)
        shaderStack = shaderStack.copy(sourceEntry = entry.copy(focus = entry.focus.copy(buttonIndex = buttonIndex)))
    }

    fun confirmSourceEntry() {
        val entry = shaderStack.sourceEntry ?: return
        when {
            entry.focus.row == TextEntryRow.FIELD ->
                shaderStack = shaderStack.copy(sourceEntry = entry.copy(focus = entry.focus.requestKeyboard()))
            entry.focus.buttonIndex == TEXT_ENTRY_CANCEL_BUTTON -> closeSourceEntry()
            else -> submitSourceEntry()
        }
    }

    fun closeSourceEntry() {
        shaderStack = shaderStack.copy(sourceEntry = null)
    }

    /**
     * Adds the source the draft URL names. A repository already listed is replaced in place with
     * the new branch and path, and its cached tree is dropped; libretro/glsl-shaders and anything
     * that is not a GitHub repository URL are refused with an inline error.
     */
    fun submitSourceEntry() {
        val entry = shaderStack.sourceEntry ?: return
        val source = ShaderSource.parseUrl(entry.draft)
        val errorRes = when {
            source == null -> R.string.settings_shader_source_error_invalid
            source.isLibretro -> R.string.settings_shader_source_error_builtin
            else -> null
        }
        if (source == null || errorRes != null) {
            shaderStack = shaderStack.copy(sourceEntry = entry.copy(errorRes = errorRes))
            return
        }
        val current = shaderStack.shaderSources
        val existing = current.indexOfFirst { it.key == source.key }
        val updated = if (existing >= 0) {
            current.toMutableList().apply { set(existing, source) }
        } else {
            current + source
        }
        libraries.remove(source.key)
        shaderStack = shaderStack.copy(
            sourceEntry = null,
            shaderSources = updated,
            remotePresets = shaderStack.remotePresets.filterNot { it.sourceKey == source.key },
            sourceStatuses = shaderStack.sourceStatuses + (source.key to ShaderRemoteStatus.LOADING),
            shaderPickerCategory = null
        )
        focusSourceRow(source.key)
        scope.launch {
            withContext(Dispatchers.IO) {
                shaderRegistry.getSourceCacheFile(source).delete()
                sourceStore.save(updated)
            }
            loadSource(source)
        }
    }

    /**
     * Opens the removal confirm for the focused row when it is a user source. Returns false
     * when the focused row is anything else.
     */
    fun requestRemoveFocusedSource(): Boolean {
        val row = pickerRows().getOrNull(shaderStack.shaderPickerFocusIndex) as? ShaderPickerRow.Category
            ?: return false
        val sourceKey = row.category.sourceKey ?: return false
        shaderStack = shaderStack.copy(sourceRemoval = ShaderSourceRemovalState(sourceKey, row.category.key))
        return true
    }

    fun moveSourceRemovalFocus(delta: Int) {
        val removal = shaderStack.sourceRemoval ?: return
        shaderStack = shaderStack.copy(
            sourceRemoval = removal.copy(focusIndex = (removal.focusIndex + delta).mod(REMOVAL_BUTTONS))
        )
    }

    fun confirmSourceRemovalSelection() {
        val removal = shaderStack.sourceRemoval ?: return
        if (removal.focusIndex == REMOVAL_CONFIRM_BUTTON) removeSource(removal.sourceKey) else cancelSourceRemoval()
    }

    fun cancelSourceRemoval() {
        shaderStack = shaderStack.copy(sourceRemoval = null)
    }

    /**
     * Drops the user source [sourceKey] and its cached tree. Presets already downloaded from it
     * stay in the custom folder, where a saved chain may still use them.
     */
    fun removeSource(sourceKey: String) {
        val source = sourceFor(sourceKey) ?: return cancelSourceRemoval()
        val updated = shaderStack.shaderSources.filterNot { it.key == sourceKey }
        libraries.remove(sourceKey)
        shaderStack = shaderStack.copy(
            sourceRemoval = null,
            shaderSources = updated,
            remotePresets = shaderStack.remotePresets.filterNot { it.sourceKey == sourceKey },
            sourceStatuses = shaderStack.sourceStatuses - sourceKey
        )
        val maxIndex = (pickerRows().size - 1).coerceAtLeast(0)
        shaderStack = shaderStack.copy(shaderPickerFocusIndex = shaderStack.shaderPickerFocusIndex.coerceAtMost(maxIndex))
        scope.launch(Dispatchers.IO) {
            shaderRegistry.getSourceCacheFile(source).delete()
            sourceStore.save(updated)
        }
    }

    private fun openImportBrowser() {
        shaderStack = shaderStack.copy(showImportBrowser = true, importError = null)
    }

    fun dismissImportBrowser() {
        shaderStack = shaderStack.copy(showImportBrowser = false)
    }

    /**
     * Imports the file at [path] picked in the file browser, then lists it and focuses the first
     * imported shader at the top level of the picker.
     */
    fun importShaderFile(path: String) {
        shaderStack = shaderStack.copy(showImportBrowser = false, importing = true, importError = null)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ShaderFileImporter.import(File(path), shaderRegistry.getCustomShadersDir()) }
                    .onSuccess {
                        shaderRegistry.invalidateInstalledCache()
                        shaderRegistry.getShadersForPicker()
                    }
            }
            val outcome = result.getOrNull()
            if (outcome is ShaderFileImporter.Result.Imported) {
                shaderStack = shaderStack.copy(
                    importing = false,
                    shaderPickerCategory = null,
                    pickerRevision = shaderStack.pickerRevision + 1
                )
                val importedId = outcome.presetPaths.firstOrNull()
                    ?.let { ShaderRegistry.CUSTOM_PREFIX + it.substringBeforeLast('.') }
                val index = pickerRows().indexOfFirst { it is ShaderPickerRow.Shader && it.entry.id == importedId }
                if (index >= 0) shaderStack = shaderStack.copy(shaderPickerFocusIndex = index)
                return@launch
            }
            result.exceptionOrNull()?.let { Log.w(TAG, "Importing $path failed: ${it.message}") }
            val error = when (outcome) {
                is ShaderFileImporter.Result.MissingFiles ->
                    ShaderImportError(R.string.settings_shader_import_error_missing, outcome.paths.joinToString())
                ShaderFileImporter.Result.NoPresets ->
                    ShaderImportError(R.string.settings_shader_import_error_no_presets)
                else -> ShaderImportError(R.string.settings_shader_import_error_failed)
            }
            shaderStack = shaderStack.copy(importing = false, importError = error)
        }
    }

    private fun focusSourceRow(sourceKey: String) {
        val index = pickerRows().indexOfFirst { it is ShaderPickerRow.Category && it.category.sourceKey == sourceKey }
        if (index >= 0) shaderStack = shaderStack.copy(shaderPickerFocusIndex = index)
    }

    private fun loadSource(source: ShaderSource) {
        shaderStack = shaderStack.copy(sourceStatuses = shaderStack.sourceStatuses + (source.key to ShaderRemoteStatus.LOADING))
        scope.launch {
            val loaded = shaderDownloader.loadLibrary(source, shaderRegistry.getSourceCacheFile(source))
                .mapCatching { tree ->
                    tree to withContext(Dispatchers.Default) {
                        tree.presetsFor(source).map { shaderRegistry.remotePresetEntry(source, it) }
                    }
                }
            val stillListed = source.isLibretro || shaderStack.shaderSources.any { it.key == source.key }
            if (!stillListed) return@launch
            shaderStack = loaded.fold(
                onSuccess = { (tree, entries) ->
                    libraries[source.key] = tree
                    shaderStack.copy(
                        remotePresets = shaderStack.remotePresets.filterNot { it.sourceKey == source.key } + entries,
                        sourceStatuses = shaderStack.sourceStatuses + (source.key to ShaderRemoteStatus.READY)
                    )
                },
                onFailure = { error ->
                    Log.w(TAG, "Loading shader source ${source.label} failed: ${error.message}")
                    shaderStack.copy(sourceStatuses = shaderStack.sourceStatuses + (source.key to ShaderRemoteStatus.FAILED))
                }
            )
        }
    }

    private suspend fun finishDownload(entry: ShaderRegistry.ShaderEntry, failure: Throwable?) {
        if (failure != null) {
            Log.w(TAG, "Download of ${entry.id} failed: ${failure.message}")
            shaderStack = shaderStack.copy(downloadingShaderId = null, failedShaderId = entry.id)
            return
        }
        withContext(Dispatchers.IO) {
            shaderRegistry.invalidateInstalledCache()
            shaderRegistry.getShadersForPicker()
        }
        shaderStack = shaderStack.copy(
            downloadingShaderId = null,
            pickerRevision = shaderStack.pickerRevision + 1
        )
        addShaderToStack(entry.id, entry.displayName)
    }

    private fun refreshPickerSources() {
        scope.launch {
            val stored = withContext(Dispatchers.IO) {
                shaderRegistry.importArchives()
                shaderRegistry.invalidateInstalledCache()
                shaderRegistry.getShadersForPicker()
                sourceStore.load()
            }
            val storedKeys = stored.mapTo(HashSet()) { it.key }
            shaderStack = shaderStack.copy(
                shaderSources = stored,
                remotePresets = shaderStack.remotePresets.filter {
                    it.sourceKey == ShaderSource.LIBRETRO.key || it.sourceKey in storedKeys
                },
                pickerRevision = shaderStack.pickerRevision + 1
            )
            for (source in listOf(ShaderSource.LIBRETRO) + stored) {
                val status = shaderStack.sourceStatuses[source.key]
                if (status != ShaderRemoteStatus.READY && status != ShaderRemoteStatus.LOADING) loadSource(source)
            }
        }
    }

    private fun loadParamsForSelectedShader() {
        paramsJob?.cancel()
        val entry = shaderStack.selectedEntry
        shaderStack = shaderStack.copy(selectedShaderParams = emptyList())
        if (entry == null) return
        paramsJob = scope.launch {
            val params = withContext(Dispatchers.IO) {
                val registryEntry = shaderRegistry.findById(entry.shaderId)
                    ?: return@withContext emptyList()
                shaderRegistry.loadShaderParameters(registryEntry).map { p ->
                    ShaderParamDef(
                        name = p.name,
                        description = p.description,
                        initial = p.initial,
                        min = p.min,
                        max = p.max,
                        step = p.step
                    )
                }
            }
            if (shaderStack.selectedEntry?.shaderId == entry.shaderId) {
                shaderStack = shaderStack.copy(selectedShaderParams = params)
            }
        }
    }

    private fun notifyChainChanged() {
        onChainChanged?.invoke(getChainConfig())
    }
}
