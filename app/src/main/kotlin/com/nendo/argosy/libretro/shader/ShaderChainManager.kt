package com.nendo.argosy.libretro.shader

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.input.InputDispatcher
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
import com.nendo.argosy.ui.screens.settings.ShaderTabOption
import com.nendo.argosy.ui.screens.settings.holdsBack
import com.nendo.argosy.ui.screens.settings.isAddTabFocused
import com.nendo.argosy.ui.screens.settings.isOptionsOpen
import com.nendo.argosy.ui.screens.settings.shaderTabOptionEnabled
import com.nendo.argosy.ui.screens.settings.shaderTabOptionOpeningFocus
import com.nendo.argosy.ui.screens.settings.shaderTabOptionStep
import com.nendo.argosy.ui.screens.settings.shaderTabStep
import com.nendo.argosy.ui.screens.settings.swappedOrNull
import com.nendo.argosy.ui.screens.settings.tabFocusIndex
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
    private val previewsGameFrame: Boolean,
    private val onChainChanged: ((ShaderChainConfig) -> Unit)? = null,
    private val wrapMode: () -> MenuWrapMode = { MenuWrapMode.HARD_STOP }
) {
    companion object {
        private const val TAG = "ShaderChainManager"
        private const val PREVIEW_SIM_HEIGHT = 224
        private const val PREVIEW_UPSCALE = 3
        private const val PREVIEW_NATIVE_MAX_HEIGHT = 480
        private const val PREVIEW_MAX_OUTPUT_HEIGHT = 1440
        private const val SOURCE_ENTRY_BUTTONS = 2
        private const val REMOVAL_BUTTONS = 2
        private const val REMOVAL_CONFIRM_BUTTON = 1

        /**
         * The size the preview feeds the chain. A frame from the running game keeps its resolution.
         * Any other picture keeps it up to 480 lines and is scaled to 224 lines above that.
         */
        fun previewInputSize(width: Int, height: Int, isGameFrame: Boolean): Pair<Int, Int> {
            if (width <= 0 || height <= 0) return 1 to 1
            if (isGameFrame || height <= PREVIEW_NATIVE_MAX_HEIGHT) return width to height
            val scaledWidth = (PREVIEW_SIM_HEIGHT * width.toFloat() / height).toInt().coerceAtLeast(1)
            return scaledWidth to PREVIEW_SIM_HEIGHT
        }

        /**
         * The size the chain draws at: three times the input, up to 1440 lines.
         */
        fun previewOutputSize(inputWidth: Int, inputHeight: Int): Pair<Int, Int> {
            val height = (inputHeight * PREVIEW_UPSCALE).coerceAtMost(PREVIEW_MAX_OUTPUT_HEIGHT)
            return (inputWidth.toLong() * height / inputHeight).toInt().coerceAtLeast(1) to height
        }
    }

    var shaderStack by mutableStateOf(ShaderStackState())
        private set

    var previewBitmap by mutableStateOf<ImageBitmap?>(null)
        private set

    var previewState by mutableStateOf(ShaderPreviewState.RENDERING)
        private set

    private var previewJob: Job? = null
    private var paramsJob: Job? = null
    private val libraries = mutableMapOf<String, ShaderLibrary>()

    val pickerInputHandler: InputHandler = ShaderPickerInputHandler(this)

    val chainInputHandler: InputHandler = ShaderChainInputHandler(this)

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
            addTabFocused = false,
            inValues = false,
            optionsFocusIndex = null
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
            showShaderPicker = false,
            addTabFocused = false,
            inValues = false
        )
        loadParamsForSelectedShader()
        notifyChainChanged()
        renderPreview()
    }

    fun removeShaderFromStack() {
        if (shaderStack.selectedEntry == null) return
        val newEntries = shaderStack.entries.toMutableList().apply {
            removeAt(shaderStack.selectedIndex)
        }
        val newIndex = shaderStack.selectedIndex
            .coerceAtMost((newEntries.size - 1).coerceAtLeast(0))
        shaderStack = shaderStack.copy(
            entries = newEntries,
            selectedIndex = newIndex,
            paramFocusIndex = 0,
            addTabFocused = newEntries.isEmpty(),
            inValues = false,
            optionsFocusIndex = null
        )
        loadParamsForSelectedShader()
        notifyChainChanged()
        renderPreview()
    }

    /**
     * Shifts the selected shader [delta] places along the chain and keeps it selected. False at
     * either end of the chain and while the Add Shader tab holds focus.
     */
    fun moveSelectedShader(delta: Int): Boolean {
        if (shaderStack.isAddTabFocused) return false
        val from = shaderStack.selectedIndex
        val moved = shaderStack.entries.swappedOrNull(from, from + delta) ?: return false
        shaderStack = shaderStack.copy(entries = moved, selectedIndex = from + delta)
        notifyChainChanged()
        debouncedRenderPreview()
        return true
    }

    /**
     * Puts the tab focus on tab [index], where the Add Shader tab follows the last shader, and
     * leaves the values and the catalogue.
     */
    fun focusTab(index: Int) {
        val entries = shaderStack.entries
        if (index !in 0..entries.size) return
        val wasPickerOpen = shaderStack.showShaderPicker
        if (wasPickerOpen) dismissShaderPicker()
        if (index == entries.size) {
            shaderStack = shaderStack.copy(addTabFocused = true, inValues = false)
            return
        }
        val changed = index != shaderStack.selectedIndex
        shaderStack = shaderStack.copy(
            selectedIndex = index,
            paramFocusIndex = if (changed) 0 else shaderStack.paramFocusIndex,
            addTabFocused = false
        )
        if (changed) loadParamsForSelectedShader()
    }

    /**
     * Moves the tab focus [delta] tabs. False at either end of the row, which does not wrap.
     */
    fun moveTabFocus(delta: Int): Boolean {
        val next = shaderTabStep(shaderStack.tabFocusIndex, delta, shaderStack.entries.size) ?: return false
        focusTab(next)
        return true
    }

    /**
     * Confirm on the focused tab: the catalogue for the Add Shader tab, the values for a shader
     * that has any. False when the shader has no values to enter.
     */
    fun enterFocusedTab(): Boolean {
        if (shaderStack.isAddTabFocused) {
            showShaderPicker()
            return true
        }
        if (shaderStack.selectedShaderParams.isEmpty()) return false
        shaderStack = shaderStack.copy(inValues = true)
        return true
    }

    fun leaveValues() {
        shaderStack = shaderStack.copy(inValues = false)
    }

    /**
     * Back, one level at a time: the catalogue, then the Options menu, then the values. False
     * when focus already sits on the tabs and the host leaves the screen.
     */
    fun back(): Boolean {
        if (!shaderStack.holdsBack) return false
        when {
            shaderStack.showShaderPicker -> navigateBackInShaderPicker()
            shaderStack.isOptionsOpen -> closeTabOptions()
            else -> leaveValues()
        }
        return true
    }

    fun openTabOptions(): Boolean {
        if (shaderStack.isAddTabFocused || shaderStack.showShaderPicker) return false
        shaderStack = shaderStack.copy(
            optionsFocusIndex = shaderTabOptionOpeningFocus(shaderStack.selectedIndex, shaderStack.entries.size)
        )
        return true
    }

    fun closeTabOptions() {
        shaderStack = shaderStack.copy(optionsFocusIndex = null)
    }

    fun moveTabOptionsFocus(delta: Int): Boolean {
        val current = shaderStack.optionsFocusIndex ?: return false
        val next = shaderTabOptionStep(current, delta, shaderStack.selectedIndex, shaderStack.entries.size)
        shaderStack = shaderStack.copy(optionsFocusIndex = next)
        return next != current
    }

    /**
     * Runs [option] on the selected shader. A move keeps the menu open on the same action while
     * it can still run; Remove closes it.
     */
    fun runTabOption(option: ShaderTabOption): Boolean {
        if (!shaderTabOptionEnabled(option, shaderStack.selectedIndex, shaderStack.entries.size)) return false
        when (option) {
            ShaderTabOption.MOVE_LEFT -> moveSelectedShader(-1)
            ShaderTabOption.MOVE_RIGHT -> moveSelectedShader(1)
            ShaderTabOption.REMOVE -> {
                removeShaderFromStack()
                return true
            }
        }
        val index = shaderStack.selectedIndex
        val size = shaderStack.entries.size
        if (shaderStack.optionsFocusIndex != null && !shaderTabOptionEnabled(option, index, size)) {
            shaderStack = shaderStack.copy(optionsFocusIndex = shaderTabOptionOpeningFocus(index, size))
        }
        return true
    }

    fun confirmTabOption(): Boolean {
        val option = shaderStack.optionsFocusIndex?.let(ShaderTabOption.entries::getOrNull) ?: return false
        return runTabOption(option)
    }

    fun moveShaderParamFocus(delta: Int): Boolean {
        if (shaderStack.selectedShaderParams.isEmpty()) return false
        val newIndex = InputDispatcher.computeWrappedIndex(
            shaderStack.paramFocusIndex,
            delta,
            shaderStack.maxParamFocusIndex,
            wrapMode()
        )
        if (newIndex == shaderStack.paramFocusIndex) return false
        shaderStack = shaderStack.copy(paramFocusIndex = newIndex)
        return true
    }

    /**
     * Touch on a value row: focus moves to value [index] and into the values.
     */
    fun focusShaderParam(index: Int) {
        if (index !in shaderStack.selectedShaderParams.indices) return
        shaderStack = shaderStack.copy(paramFocusIndex = index, inValues = true)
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
            importError = null,
            addTabFocused = true,
            inValues = false,
            optionsFocusIndex = null
        )
        refreshPickerSources()
        debouncedRenderPreview()
    }

    fun dismissShaderPicker() {
        shaderStack = shaderStack.copy(
            showShaderPicker = false,
            shaderPickerCategory = null,
            sourceEntry = null,
            sourceRemoval = null,
            showImportBrowser = false
        )
        debouncedRenderPreview()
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
        debouncedRenderPreview()
    }

    fun setShaderPickerFocusIndex(index: Int) {
        if (index == shaderStack.shaderPickerFocusIndex) return
        shaderStack = shaderStack.copy(shaderPickerFocusIndex = index)
        debouncedRenderPreview()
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
        val remoteIds = remote.mapTo(HashSet()) { it.id }
        val local = shaderRegistry.getShadersForPicker().filter { it.id !in remoteIds }
        val builtIn = ShaderPickerCatalog.builtInCategoryOf(category)
        if (builtIn != null) {
            return local.filter { it.category == builtIn }.map { ShaderPickerRow.Shader(it) }
        }
        if (category != null) {
            return ShaderPickerCatalog.categoryPresets(remote, category).map { ShaderPickerRow.Shader(it) }
        }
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
        val newIndex = InputDispatcher.computeWrappedIndex(
            shaderStack.shaderPickerFocusIndex,
            delta,
            maxIndex,
            wrapMode()
        )
        setShaderPickerFocusIndex(newIndex)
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
        setShaderPickerFocusIndex(targetIndex)
    }

    private fun previewChainConfig(): ShaderChainConfig {
        val chain = getChainConfig()
        if (!shaderStack.showShaderPicker) return chain
        val focused = pickerRows().getOrNull(shaderStack.shaderPickerFocusIndex) as? ShaderPickerRow.Shader
            ?: return chain
        if (!shaderRegistry.isInstalled(focused.entry)) return chain
        return chain.copy(entries = chain.entries + ShaderChainConfig.Entry(shaderId = focused.entry.id))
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

    private suspend fun publishPreview(bitmap: ImageBitmap?, state: ShaderPreviewState) {
        withContext(Dispatchers.Main) {
            previewBitmap = bitmap
            previewState = state
        }
    }

    fun renderPreview() {
        previewJob?.cancel()
        val chain = previewChainConfig()
        previewState = ShaderPreviewState.RENDERING
        previewJob = scope.launch(Dispatchers.Default) {
            val sourceBitmap = previewInputProvider()
            if (sourceBitmap == null) {
                publishPreview(null, ShaderPreviewState.NO_SOURCE)
                return@launch
            }

            if (chain.entries.isEmpty()) {
                publishPreview(sourceBitmap.asImageBitmap(), ShaderPreviewState.READY)
                return@launch
            }

            val shaderConfig = withContext(Dispatchers.IO) { shaderRegistry.resolveCompiledChain(chain) }

            val result = if (shaderConfig is ShaderConfig.Custom) {
                val (simWidth, simHeight) = previewInputSize(sourceBitmap.width, sourceBitmap.height, previewsGameFrame)
                val inputBitmap = Bitmap.createScaledBitmap(
                    sourceBitmap, simWidth, simHeight, true
                )
                if (inputBitmap !== sourceBitmap) sourceBitmap.recycle()

                val (outputWidth, outputHeight) = previewOutputSize(simWidth, simHeight)
                val rendered = previewRenderer.render(
                    inputBitmap = inputBitmap,
                    shaderConfig = shaderConfig,
                    outputWidth = outputWidth,
                    outputHeight = outputHeight
                )
                inputBitmap.recycle()
                rendered
            } else {
                Log.w(TAG, "Preview: no pass of the chain could be loaded or compiled")
                null
            }

            if (result == null) {
                publishPreview(null, ShaderPreviewState.FAILED)
            } else {
                publishPreview(result.asImageBitmap(), ShaderPreviewState.READY)
            }
        }
    }

    fun debouncedRenderPreview() {
        previewJob?.cancel()
        previewState = ShaderPreviewState.RENDERING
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
            else -> {
                shaderStack = shaderStack.copy(
                    shaderPickerCategory = category.key,
                    shaderPickerCategoryFocusIndex = shaderStack.shaderPickerFocusIndex,
                    shaderPickerFocusIndex = 0,
                    failedShaderId = null
                )
                debouncedRenderPreview()
            }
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
                val importedId = outcome.presetPaths.firstOrNull()?.let { ShaderRegistry.customIdOf(it) }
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
