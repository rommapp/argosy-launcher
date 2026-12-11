package com.nendo.argosy.libretro.shader

import android.content.Context
import android.util.Log
import com.swordfish.libretrodroid.ShaderConfig
import com.swordfish.libretrodroid.SlangCompilerNative
import java.io.File

class ShaderRegistry(private val context: Context) {

    enum class Category {
        CRT, HANDHELD, SCALING, SCANLINES, SHARPENING, ANTI_ALIASING, OTHER
    }

    /**
     * CATALOG entries are single .glsl files fetched into the catalog folder. CUSTOM entries are
     * files under the custom folder. REMOTE entries are presets of a [ShaderSource] not yet
     * downloaded; once installed the same id is served as CUSTOM.
     */
    enum class Source { CATALOG, CUSTOM, REMOTE }

    /**
     * A shader the picker can offer. For a REMOTE entry, [libraryCategory] is the picker category
     * it is listed under (a libretro top-level folder, or a user source's owner/repo) and
     * [sourceKey] the [ShaderSource.key] it downloads from; both are null for every other entry.
     */
    data class ShaderEntry(
        val id: String,
        val displayName: String,
        val category: Category,
        val source: Source,
        val githubPath: String = "",
        val preInstall: Boolean = false,
        val description: String? = null,
        val libraryCategory: String? = null,
        val sourceKey: String? = null
    )

    @Volatile
    private var installedCache: Set<String>? = null

    @Volatile
    private var customCache: List<ShaderEntry>? = null

    fun getInstalledIds(): Set<String> {
        installedCache?.let { return it }
        val dir = getCatalogDir()
        val ids = if (dir.exists()) {
            dir.listFiles()
                ?.filter { it.extension == "glsl" }
                ?.map { it.nameWithoutExtension }
                ?.toSet()
                ?: emptySet()
        } else {
            emptySet()
        }
        installedCache = ids
        return ids
    }

    fun invalidateInstalledCache() {
        installedCache = null
        customCache = null
    }

    private val catalogShaders = listOf(
        // --- CRT: Pre-install ---
        ShaderEntry(
            "crt-easymode", "CRT EasyMode", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-easymode.glsl", preInstall = true,
            description = "Flat CRT with configurable scanlines and shadow mask"
        ),
        ShaderEntry(
            "crt-lottes", "CRT Lottes", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-lottes.glsl", preInstall = true,
            description = "Tim Lottes' CRT approximation"
        ),
        ShaderEntry(
            "crt-geom", "CRT Geom", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-geom.glsl", preInstall = true,
            description = "Classic CRT geometry simulation"
        ),
        ShaderEntry(
            "crt-hyllian", "CRT Hyllian", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/hyllian/crt-hyllian.glsl", preInstall = true,
            description = "CRT with phosphor glow"
        ),
        ShaderEntry(
            "zfast_crt", "zFast CRT", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/zfast_crt.glsl", preInstall = true,
            description = "Lightweight fast CRT"
        ),
        ShaderEntry(
            "crt-aperture", "CRT Aperture", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-aperture.glsl", preInstall = true,
            description = "CRT with aperture grille"
        ),
        ShaderEntry(
            "crt-pi", "CRT Pi", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-pi.glsl", preInstall = true,
            description = "CRT optimized for low-power devices"
        ),
        ShaderEntry(
            "fakelottes", "Fake Lottes", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/fakelottes.glsl", preInstall = true,
            description = "Simplified Lottes CRT approximation"
        ),
        // --- CRT: Extended catalog ---
        ShaderEntry(
            "crt-hyllian-fast", "CRT Hyllian Fast", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/hyllian/crt-hyllian-fast.glsl"
        ),
        ShaderEntry(
            "crt-lottes-fast", "CRT Lottes Fast", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-lottes-fast.glsl"
        ),
        ShaderEntry(
            "crt-lottes-mini", "CRT Lottes Mini", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-lottes-mini.glsl"
        ),
        ShaderEntry(
            "crt-caligari", "CRT Caligari", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-caligari.glsl"
        ),
        ShaderEntry(
            "crt-cgwg-fast", "CRT CGWG Fast", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-cgwg-fast.glsl"
        ),
        ShaderEntry(
            "crt-gdv-mini", "CRT GDV Mini", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-gdv-mini.glsl"
        ),
        ShaderEntry(
            "crt-mattias", "CRT Mattias", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-mattias.glsl"
        ),
        ShaderEntry(
            "crt-nes-mini", "CRT NES Mini", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-nes-mini.glsl"
        ),
        ShaderEntry(
            "crt-nobody", "CRT Nobody", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-nobody.glsl"
        ),
        ShaderEntry(
            "crt-1tap", "CRT 1-Tap", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/crt-Ntap/crt-1tap.glsl"
        ),
        ShaderEntry(
            "crt-beam", "CRT Beam", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/CRT-Beam.glsl"
        ),
        ShaderEntry(
            "fakelottes-geom", "Fake Lottes Geom", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/fakelottes-geom.glsl"
        ),
        ShaderEntry(
            "yee64", "Yee64", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/yee64.glsl"
        ),
        ShaderEntry(
            "yeetron", "Yeetron", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/yeetron.glsl"
        ),
        ShaderEntry(
            "zfast_crt_geo", "zFast CRT Geo", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/zfast_crt_geo.glsl"
        ),
        ShaderEntry(
            "tvout-tweaks", "TV-Out Tweaks", Category.CRT, Source.CATALOG,
            githubPath = "crt/shaders/tvout-tweaks.glsl"
        ),
        // --- HANDHELD: Pre-install ---
        ShaderEntry(
            "lcd1x", "LCD 1x", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/lcd1x.glsl", preInstall = true,
            description = "Clean LCD subpixel emulation"
        ),
        ShaderEntry(
            "lcd3x", "LCD 3x", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/lcd3x.glsl", preInstall = true,
            description = "LCD subpixel grid at 3x scale"
        ),
        ShaderEntry(
            "zfast_lcd", "zFast LCD", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/zfast_lcd.glsl", preInstall = true,
            description = "Lightweight LCD filter"
        ),
        ShaderEntry(
            "dot", "Dot Matrix", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/dot.glsl", preInstall = true,
            description = "Dot matrix display effect"
        ),
        ShaderEntry(
            "retro-v2", "Retro v2", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/retro-v2.glsl", preInstall = true,
            description = "Retro handheld screen look"
        ),
        // --- HANDHELD: Extended catalog ---
        ShaderEntry(
            "bevel", "Bevel", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/bevel.glsl"
        ),
        ShaderEntry(
            "lcd1x_nds", "LCD 1x NDS", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/lcd1x_nds.glsl"
        ),
        ShaderEntry(
            "lcd1x_psp", "LCD 1x PSP", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/lcd1x_psp.glsl"
        ),
        ShaderEntry(
            "sameboy-lcd", "SameBoy LCD", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/sameboy-lcd.glsl"
        ),
        ShaderEntry(
            "gba-color", "GBA Color", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/color/gba-color.glsl"
        ),
        ShaderEntry(
            "gbc-color", "GBC Color", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/color/gbc-color.glsl"
        ),
        ShaderEntry(
            "nds-color", "NDS Color", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/color/nds-color.glsl"
        ),
        ShaderEntry(
            "psp-color", "PSP Color", Category.HANDHELD, Source.CATALOG,
            githubPath = "handheld/shaders/color/psp-color.glsl"
        ),
        // --- SCALING: Pre-install ---
        ShaderEntry(
            "sharp-bilinear", "Sharp Bilinear", Category.SCALING, Source.CATALOG,
            githubPath = "interpolation/shaders/sharp-bilinear.glsl", preInstall = true,
            description = "Integer prescale with bilinear smoothing"
        ),
        ShaderEntry(
            "sharp-bilinear-simple", "Sharp Bilinear Simple", Category.SCALING, Source.CATALOG,
            githubPath = "interpolation/shaders/sharp-bilinear-simple.glsl", preInstall = true,
            description = "Simplified sharp bilinear scaling"
        ),
        ShaderEntry(
            "pixellate", "Pixellate", Category.SCALING, Source.CATALOG,
            githubPath = "interpolation/shaders/pixellate.glsl", preInstall = true,
            description = "Clean integer pixel scaling"
        ),
        // --- SCALING: Extended catalog ---
        ShaderEntry(
            "quilez", "Quilez", Category.SCALING, Source.CATALOG,
            githubPath = "interpolation/shaders/quilez.glsl"
        ),
        ShaderEntry(
            "aann", "AA Nearest Neighbor", Category.SCALING, Source.CATALOG,
            githubPath = "interpolation/shaders/aann.glsl"
        ),
        ShaderEntry(
            "smootheststep", "Smoothest Step", Category.SCALING, Source.CATALOG,
            githubPath = "interpolation/shaders/smootheststep.glsl"
        ),
        ShaderEntry(
            "sharp-bilinear-scanlines", "Sharp Bilinear Scanlines", Category.SCALING, Source.CATALOG,
            githubPath = "interpolation/shaders/sharp-bilinear-scanlines.glsl"
        ),
        // --- SCANLINES: Pre-install ---
        ShaderEntry(
            "scanline", "Scanline", Category.SCANLINES, Source.CATALOG,
            githubPath = "scanlines/shaders/scanline.glsl", preInstall = true,
            description = "Simple scanline overlay"
        ),
        // --- SCANLINES: Extended catalog ---
        ShaderEntry(
            "scanlines-sine-abs", "Scanlines Sine", Category.SCANLINES, Source.CATALOG,
            githubPath = "scanlines/shaders/scanlines-sine-abs.glsl"
        ),
        ShaderEntry(
            "scanline-fract", "Scanline Fract", Category.SCANLINES, Source.CATALOG,
            githubPath = "scanlines/shaders/scanline-fract.glsl"
        ),
        ShaderEntry(
            "res-independent-scanlines", "Res-Independent Scanlines", Category.SCANLINES, Source.CATALOG,
            githubPath = "scanlines/shaders/res-independent-scanlines.glsl"
        ),
        // --- SHARPENING: Pre-install ---
        // NOTE: adaptive-sharpen.glsl removed - uses #version 130 and float[]() array
        // constructor syntax which are incompatible with GLES 3.0
        ShaderEntry(
            "fast-sharpen", "Fast Sharpen", Category.SHARPENING, Source.CATALOG,
            githubPath = "sharpen/shaders/fast-sharpen.glsl", preInstall = true,
            description = "Lightweight sharpening pass"
        ),
        // --- ANTI_ALIASING: Pre-install ---
        ShaderEntry(
            "fxaa", "FXAA", Category.ANTI_ALIASING, Source.CATALOG,
            githubPath = "anti-aliasing/shaders/fxaa.glsl", preInstall = true,
            description = "Fast approximate anti-aliasing"
        ),
        // --- ANTI_ALIASING: Extended catalog ---
        ShaderEntry(
            "advanced-aa", "Advanced AA", Category.ANTI_ALIASING, Source.CATALOG,
            githubPath = "anti-aliasing/shaders/advanced-aa.glsl"
        ),
        ShaderEntry(
            "aa-shader-4.0", "AA Shader 4.0", Category.ANTI_ALIASING, Source.CATALOG,
            githubPath = "anti-aliasing/shaders/aa-shader-4.0.glsl"
        ),
    )

    fun getCatalogShaders(): List<ShaderEntry> = catalogShaders

    fun getPreInstalls(): List<ShaderEntry> =
        catalogShaders.filter { it.preInstall }

    fun getMissingPreInstalls(): List<ShaderEntry> =
        getPreInstalls().filter { !isInstalled(it) }

    fun isInstalled(entry: ShaderEntry): Boolean {
        return when (entry.source) {
            Source.CATALOG -> entry.id in getInstalledIds()
            Source.CUSTOM -> true
            Source.REMOTE -> customFile(entry.id)?.exists() == true
        }
    }

    /**
     * Shaders under the custom folder: .glsl, .slang, .glslp and .slangp files at its top level, and
     * only .glslp and .slangp presets in the folders below it. Folders whose name starts with a dot
     * are skipped.
     */
    fun getCustomShaders(): List<ShaderEntry> {
        customCache?.let { return it }
        val customDir = getCustomShadersDir()
        val entries = if (!customDir.exists()) {
            emptyList()
        } else {
            customDir.walkTopDown()
                .onEnter { it == customDir || !it.name.startsWith(".") }
                .filter { file ->
                    file.isFile && (file.extension in PRESET_EXTENSIONS ||
                        (file.extension in SHADER_EXTENSIONS && file.parentFile == customDir))
                }
                .map { file -> customEntry(file.relativeTo(customDir).invariantSeparatorsPath) }
                .sortedWith(compareBy({ it.category }, { it.displayName.lowercase() }))
                .toList()
        }
        customCache = entries
        return entries
    }

    /**
     * The picker entry for [source]'s preset at [repoPath]. Its id is the one the preset is served
     * under from the custom folder once downloaded. Its library category is the top-level folder
     * for the libretro source and the source's label for any other; its description is the folder
     * path between that category and the file, when there is one.
     */
    fun remotePresetEntry(source: ShaderSource, repoPath: String): ShaderEntry =
        customEntry("${source.storageFolder}/$repoPath").copy(
            source = Source.REMOTE,
            githubPath = repoPath,
            libraryCategory = if (source.isLibretro) ShaderLibrary.folderOf(repoPath) else source.label,
            sourceKey = source.key,
            description = if (source.isLibretro) subfolderOf(repoPath) else scopedFolderOf(source, repoPath)
        )

    private fun customEntry(relativePath: String): ShaderEntry {
        val withoutExtension = relativePath.substringBeforeLast('.')
        return ShaderEntry(
            id = customIdOf(relativePath),
            displayName = displayNameOf(relativePath),
            category = categoryOf(withoutExtension),
            source = Source.CUSTOM
        )
    }

    private fun customFile(id: String): File? {
        val root = getCustomShadersDir()
        val path = customPath(id)
        if (path.substringAfterLast('.', "") in SLANG_EXTENSIONS) return fileUnder(root, path)
        return fileUnder(root, "$path.$SHADER_EXTENSION")?.takeIf { it.isFile }
            ?: fileUnder(root, "$path.$PRESET_EXTENSION")
    }

    private fun categoryOf(relativePath: String): Category {
        val folders = relativePath.split('/').dropLast(1)
        for (folder in folders) {
            FOLDER_CATEGORIES[folder.lowercase()]?.let { return it }
        }
        return Category.OTHER
    }

    private fun customPath(id: String): String = id.removePrefix(CUSTOM_PREFIX)

    fun getAllShaders(): List<ShaderEntry> = catalogShaders + getCustomShaders()

    fun getShadersByCategory(): Map<Category, List<ShaderEntry>> {
        return getAllShaders().groupBy { it.category }
    }

    fun getShadersForPicker(): List<ShaderEntry> {
        val catalog = catalogShaders.sortedWith(
            compareByDescending<ShaderEntry> { isInstalled(it) }
                .thenByDescending { it.preInstall }
        )
        return catalog + getCustomShaders()
    }

    fun findById(id: String): ShaderEntry? {
        return getAllShaders().find { it.id == id }
    }

    /**
     * The renderer config for [chain]: each entry's passes in order, every pass keeping its preset's
     * scale, filter and framebuffer settings, with parameter values passed as uniforms and lookup
     * textures decoded. An entry that fails to load is left out. Reads files; call off the main thread.
     */
    fun resolveChain(chain: ShaderChainConfig): ShaderConfig = resolveChainOwned(chain).first

    private fun resolveChainOwned(chain: ShaderChainConfig): Pair<ShaderConfig, List<Int>> {
        if (chain.entries.isEmpty()) return ShaderConfig.Default to emptyList()

        val passes = mutableListOf<ShaderConfig.Custom.ShaderPass>()
        val owners = mutableListOf<Int>()
        val textures = mutableListOf<ShaderConfig.Custom.ShaderTexture>()
        var feedbackPass = -1

        for ((entryIndex, chainEntry) in chain.entries.withIndex()) {
            val entry = findById(chainEntry.shaderId) ?: continue
            try {
                val loaded = loadShader(entry)
                val root = rootOf(entry)
                val decoded = loaded.textures.map { texture ->
                    val file = fileUnder(root, texture.path)
                        ?: throw IllegalArgumentException("Lookup texture outside the shader folder: ${texture.path}")
                    ShaderTextureDecoder.decode(file, texture)
                }
                val values = loaded.parameterValues(chainEntry.params)
                val textureOffset = textures.size
                if (feedbackPass < 0 && loaded.feedbackPass >= 0) {
                    feedbackPass = passes.size + loaded.feedbackPass
                }
                passes += loaded.passes.map { pass ->
                    pass.copy(
                        textures = pass.textures.map { it + textureOffset },
                        parameters = values
                    )
                }
                repeat(loaded.passes.size) { owners += entryIndex }
                textures += decoded
            } catch (e: Exception) {
                Log.e(TAG, "resolveChain: failed for ${entry.id}: ${e.message}")
            }
        }

        if (passes.isEmpty()) return ShaderConfig.Default to emptyList()
        return ShaderConfig.Custom(
            passes = passes,
            textures = textures,
            feedbackPass = feedbackPass
        ) to owners
    }

    private val slangCompiler: SlangChainCompiler by lazy {
        val cache = SlangCompileCache(File(context.cacheDir, COMPILED_CACHE_FOLDER), SlangCompilerNative.version) { input ->
            SlangCompilerNative.compilePass(
                vertex = input.vertex,
                fragment = input.fragment,
                passNumber = input.passNumber,
                aliases = input.aliases,
                textureNames = input.textureNames,
                parameterNames = input.parameterNames,
                glslVersion = input.glslVersion
            )
        }
        SlangChainCompiler(cache, SlangCompilerNative::targetGlslVersion)
    }

    /**
     * [resolveChain] with every slang pass compiled, from the on-disk cache where it has the pass.
     * A shader with a pass that does not compile drops out and the rest of the chain is kept;
     * [ShaderConfig.Default] once none is left. Null with [cachedOnly] when a pass is not cached.
     * Callers asking for a pass already compiling share that compile. Compiling takes seconds for
     * long chains; call on an I/O dispatcher.
     */
    suspend fun resolveCompiledChain(chain: ShaderChainConfig, cachedOnly: Boolean = false): ShaderConfig? {
        var remaining = chain
        while (true) {
            val (config, owners) = resolveChainOwned(remaining)
            if (config !is ShaderConfig.Custom || config.passes.none { it.slang }) return config
            when (val outcome = slangCompiler.compileReporting(config, cachedOnly)) {
                is SlangCompileOutcome.Compiled -> return outcome.config
                SlangCompileOutcome.NotCached -> return null
                is SlangCompileOutcome.Failed -> {
                    val dropped = owners.getOrNull(outcome.passIndex) ?: return ShaderConfig.Default
                    Log.w(TAG, "resolveCompiledChain: dropping ${remaining.entries[dropped].shaderId}, it did not compile")
                    remaining = remaining.copy(entries = remaining.entries.filterIndexed { index, _ -> index != dropped })
                }
            }
        }
    }

    /**
     * The parameters [entry] declares across all its passes, with the values its preset sets as
     * defaults. Empty when it cannot load.
     */
    fun loadShaderParameters(entry: ShaderEntry): List<GlslParser.ShaderParameter> =
        try {
            loadShader(entry).parameters
        } catch (_: Exception) {
            emptyList()
        }

    fun loadShader(entry: ShaderEntry): LoadedShader {
        val root = rootOf(entry)
        val read = readerUnder(root)
        return when (entry.source) {
            Source.CATALOG -> {
                if (!File(root, "${entry.id}.$SHADER_EXTENSION").exists()) {
                    throw IllegalStateException("Shader not downloaded: ${entry.id}")
                }
                ShaderPresetLoader.loadGlsl("${entry.id}.$SHADER_EXTENSION", read)
            }
            Source.CUSTOM, Source.REMOTE -> {
                val file = customFile(entry.id)?.takeIf { it.isFile }
                    ?: throw IllegalArgumentException("Shader not found: ${customPath(entry.id)}")
                ShaderPresetLoader.load(file.relativeTo(root).invariantSeparatorsPath, read)
            }
        }
    }

    private fun rootOf(entry: ShaderEntry): File =
        if (entry.source == Source.CATALOG) getCatalogDir() else getCustomShadersDir()

    private fun readerUnder(root: File): (String) -> String? = { path ->
        fileUnder(root, path)?.takeIf { it.isFile }?.readText()
    }

    private fun fileUnder(root: File, path: String): File? {
        val normalized = GlslpParser.normalize(path)
        if (normalized.startsWith("/") || normalized == ".." || normalized.startsWith("../")) return null
        return File(root, normalized)
    }

    /**
     * Unpacks every .zip at the top of the custom folder into a folder of the same name, skipping
     * archives already unpacked. The archives stay where the user put them. Returns how many were unpacked.
     */
    fun importArchives(): Int {
        val customDir = getCustomShadersDir()
        val archives = customDir.listFiles { file -> file.isFile && file.extension.equals("zip", ignoreCase = true) }
            ?: return 0
        var imported = 0
        for (archive in archives) {
            val target = File(customDir, archive.nameWithoutExtension)
            if (target.exists()) continue
            try {
                ShaderArchiveImporter.unpack(archive, target)
                imported++
            } catch (e: Exception) {
                Log.e(TAG, "importArchives: ${archive.name} failed: ${e.message}")
            }
        }
        if (imported > 0) invalidateInstalledCache()
        return imported
    }

    fun getCatalogDir(): File {
        return File(context.getExternalFilesDir(null), "shaders/catalog")
    }

    fun getCustomShadersDir(): File {
        return File(context.getExternalFilesDir(null), "shaders/custom")
    }

    fun getSourceDir(source: ShaderSource): File = File(getCustomShadersDir(), source.storageFolder)

    fun getSourceCacheFile(source: ShaderSource): File = File(context.cacheDir, "shaders/${source.cacheFileName}")

    fun ensureDirectoriesExist() {
        getCatalogDir().mkdirs()
        getCustomShadersDir().mkdirs()
    }

    /** Deletes downloaded catalog shaders only; custom shaders are user content and untouched. */
    fun clearCatalog() {
        val dir = getCatalogDir()
        if (dir.exists()) dir.deleteRecursively()
        invalidateInstalledCache()
    }

    companion object {
        private const val TAG = "ShaderRegistry"

        /**
         * The picker label of the shader file at [path]: its file name without extension, dashes and
         * underscores as spaces, first letter upper case.
         */
        fun displayNameOf(path: String): String =
            path.substringAfterLast('/').substringBeforeLast('.')
                .replace('-', ' ')
                .replace('_', ' ')
                .replaceFirstChar { it.uppercase() }

        /**
         * The folders between the top-level folder of [repoPath] and its file, or null when there
         * are none.
         */
        fun subfolderOf(repoPath: String): String? =
            repoPath.substringAfter('/', "").substringBeforeLast('/', "").ifEmpty { null }

        /**
         * The folders between [source]'s scope path and the file at [repoPath], or null when the
         * file sits directly in the scope.
         */
        fun scopedFolderOf(source: ShaderSource, repoPath: String): String? {
            val scope = source.path.trim('/')
            val relative = if (scope.isEmpty()) repoPath else repoPath.removePrefix("$scope/")
            return relative.substringBeforeLast('/', "").ifEmpty { null }
        }

        /**
         * The id of the custom shader file at [relativePath] under the custom folder. GLSL ids drop
         * the extension; slang ids keep it, so a .slangp beside a .glslp of the same name is a
         * separate entry.
         */
        fun customIdOf(relativePath: String): String {
            val extension = relativePath.substringAfterLast('.', "")
            val path = if (extension in SLANG_EXTENSIONS) relativePath else relativePath.substringBeforeLast('.')
            return "$CUSTOM_PREFIX$path"
        }

        const val CUSTOM_PREFIX = "custom:"
        const val COMPILED_CACHE_FOLDER = "shaders/compiled"
        const val SHADER_EXTENSION = ShaderPresetLoader.GLSL_EXTENSION
        const val PRESET_EXTENSION = ShaderPresetLoader.GLSLP_EXTENSION
        const val REPO_FOLDER = "glsl-shaders"
        val SHADER_EXTENSIONS = setOf(ShaderPresetLoader.GLSL_EXTENSION, ShaderPresetLoader.SLANG_EXTENSION)
        val PRESET_EXTENSIONS = setOf(ShaderPresetLoader.GLSLP_EXTENSION, ShaderPresetLoader.SLANGP_EXTENSION)
        val SLANG_EXTENSIONS = setOf(ShaderPresetLoader.SLANG_EXTENSION, ShaderPresetLoader.SLANGP_EXTENSION)

        private val FOLDER_CATEGORIES = mapOf(
            "crt" to Category.CRT,
            "handheld" to Category.HANDHELD,
            "interpolation" to Category.SCALING,
            "pixel-art-scaling" to Category.SCALING,
            "scalefx" to Category.SCALING,
            "xbr" to Category.SCALING,
            "xbrz" to Category.SCALING,
            "hqx" to Category.SCALING,
            "scalenx" to Category.SCALING,
            "eagle" to Category.SCALING,
            "sabr" to Category.SCALING,
            "omniscale" to Category.SCALING,
            "scanlines" to Category.SCANLINES,
            "sharpen" to Category.SHARPENING,
            "anti-aliasing" to Category.ANTI_ALIASING
        )

        const val GITHUB_RAW_BASE =
            "https://raw.githubusercontent.com/libretro/glsl-shaders/master/"

        fun downloadUrl(entry: ShaderEntry): String {
            return "$GITHUB_RAW_BASE${entry.githubPath}"
        }
    }
}
