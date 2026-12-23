package com.nendo.argosy.ui.screens.setup

import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.domain.model.CoreDownloadProgress
import com.nendo.argosy.domain.model.FolderSpace
import com.nendo.argosy.domain.model.ScreenRole
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.FaceIcons
import com.nendo.argosy.ui.screens.settings.ScreenAssignment
import com.nendo.argosy.ui.screens.setup.components.ButtonCheckState
import com.nendo.argosy.ui.screens.setup.components.PadReading
import com.nendo.argosy.ui.screens.setup.components.SetupCompanionBody
import com.nendo.argosy.ui.screens.setup.components.SetupScreenBlock
import com.nendo.argosy.ui.screens.settings.sections.screenRoleTitleRes
import com.nendo.argosy.ui.screens.setup.components.screenRoleBlurbRes
import com.nendo.argosy.ui.screens.setup.components.screenRoleDetailRes
import org.junit.Assert.assertEquals
import org.junit.Test

class SetupCompanionBodyTest {

    private val glyphs = ButtonGlyphs(icons = FaceIcons.SHAPES)

    private fun bodyOf(state: SetupUiState): SetupCompanionBody = companionFor(state, glyphs).body

    private fun platform(id: Long, enabled: Boolean) = PlatformEntity(
        id = id,
        slug = "p$id",
        name = "p$id",
        shortName = "p$id",
        romExtensions = "bin",
        syncEnabled = enabled
    )

    @Test
    fun `welcome and the home page keep the brand line`() {
        assertEquals(SetupCompanionBody.Brand, bodyOf(SetupUiState(page = SetupPage.WELCOME)))
        assertEquals(SetupCompanionBody.Brand, bodyOf(SetupUiState(page = SetupPage.DEFAULT_HOME)))
    }

    @Test
    fun `the library choice carries its context and the other library views keep the brand line`() {
        val choice = SetupUiState(page = SetupPage.LIBRARY, signIn = RommSignInState(view = LibraryView.CHOICE))
        assertEquals(SetupCompanionBody.LibraryContext, bodyOf(choice))
        val address = choice.copy(signIn = RommSignInState(view = LibraryView.ADDRESS))
        assertEquals(SetupCompanionBody.Brand, bodyOf(address))
    }

    @Test
    fun `accessibility shows its purpose and the live step state`() {
        val access = SetupAccessState(restrictedSettings = true, restrictedStepDone = true)
        val body = bodyOf(SetupUiState(page = SetupPage.ACCESSIBILITY, access = access))
        assertEquals(SetupCompanionBody.Accessibility(R.string.setup_accessibility_purpose, access), body)
    }

    @Test
    fun `platforms summarise the selection against every platform`() {
        val platforms = SetupPlatformsState(all = listOf(platform(1, true), platform(2, false), platform(3, true)))
        val body = bodyOf(SetupUiState(page = SetupPage.PLATFORMS, platforms = platforms))
        assertEquals(SetupCompanionBody.Platforms(selected = 2, total = 3), body)
    }

    @Test
    fun `done carries the same summary values as the page`() {
        val cores = CoreDownloadProgress()
        val state = SetupUiState(
            page = SetupPage.DONE,
            signIn = RommSignInState(url = "https://romm.example/", gameCount = 12),
            folders = FolderChoices(internalPath = "/roms", loaded = true),
            saveSyncOn = false,
            cores = cores
        )
        assertEquals(
            SetupCompanionBody.Done(
                serverName = "romm.example",
                gameCount = 12,
                romPath = "/roms",
                saveSyncOn = false,
                cores = cores,
                localLibrary = false,
                scan = SetupMetadataScan()
            ),
            bodyOf(state)
        )
    }

    @Test
    fun `done on the local path carries the library choice and the live scan`() {
        val scan = SetupMetadataScan(running = true, evaluated = 3, total = 10)
        val state = SetupUiState(
            page = SetupPage.DONE,
            offers = SetupOffers(localLibrary = true),
            folders = FolderChoices(internalPath = "/roms", loaded = true),
            metadataScan = scan
        )
        val body = bodyOf(state) as SetupCompanionBody.Done
        assertEquals(true, body.localLibrary)
        assertEquals(scan, body.scan)
    }

    @Test
    fun `the providers page shows its context and a local library choice drops the RomM context`() {
        assertEquals(SetupCompanionBody.ProvidersContext, bodyOf(SetupUiState(page = SetupPage.METADATA_PROVIDERS)))
        val local = SetupUiState(
            page = SetupPage.LIBRARY,
            signIn = RommSignInState(view = LibraryView.CHOICE),
            libraryChoice = LibraryChoice.LOCAL
        )
        assertEquals(SetupCompanionBody.Brand, bodyOf(local))
    }

    @Test
    fun `a folder Argosy still has to create says so and an unread folder does not`() {
        val missing = FolderChoices(
            internalPath = "/roms",
            space = mapOf("/roms" to FolderSpace(freeBytes = 1, totalBytes = 2, exists = false)),
            loaded = true
        )
        assertEquals(
            SetupCompanionBody.Folder("/roms", 1, 2, exists = false),
            bodyOf(SetupUiState(page = SetupPage.FOLDERS, folders = missing))
        )
        val unread = missing.copy(space = emptyMap())
        assertEquals(
            SetupCompanionBody.Folder("/roms", null, null, exists = true),
            bodyOf(SetupUiState(page = SetupPage.FOLDERS, folders = unread))
        )
    }

    @Test
    fun `the companion title is the page title`() {
        val state = SetupUiState(page = SetupPage.SAVE_SYNC)
        assertEquals(leadFor(state).title, companionFor(state, glyphs).title)
    }

    private fun screen(key: String, number: Int, role: ScreenRole) = ScreenAssignment(
        key = key,
        displayId = number,
        number = number,
        widthPx = 1920,
        heightPx = 1080,
        builtIn = true,
        role = role
    )

    @Test
    fun `two screens show one block per screen in physical order under their own heading`() {
        val state = SetupUiState(
            page = SetupPage.SCREENS,
            screens = listOf(screen("lower", 2, ScreenRole.PRIMARY), screen("upper", 1, ScreenRole.PRESENTATION))
        )
        val companion = companionFor(state, glyphs)
        assertEquals(R.string.setup_screens_companion_title, companion.title)
        assertEquals(
            SetupCompanionBody.Screens(
                listOf(SetupScreenBlock(1, ScreenRole.PRESENTATION), SetupScreenBlock(2, ScreenRole.PRIMARY))
            ),
            companion.body
        )
    }

    @Test
    fun `setup uses the standard role names and describes only the two launcher screens`() {
        assertEquals(R.string.settings_screens_role_primary, screenRoleTitleRes(ScreenRole.PRIMARY))
        assertEquals(R.string.settings_screens_role_presentation, screenRoleTitleRes(ScreenRole.PRESENTATION))
        assertEquals(R.string.setup_screens_role_menus, screenRoleDetailRes(ScreenRole.PRIMARY))
        assertEquals(R.string.setup_screens_role_games, screenRoleDetailRes(ScreenRole.PRESENTATION))
        listOf(ScreenRole.APP_TARGET, ScreenRole.OFF).forEach { role ->
            assertEquals(null, screenRoleDetailRes(role))
            assertEquals(null, screenRoleBlurbRes(role))
        }
    }

    @Test
    fun `three screens keep the page title`() {
        val state = SetupUiState(
            page = SetupPage.SCREENS,
            screens = listOf(
                screen("a", 1, ScreenRole.PRIMARY),
                screen("b", 2, ScreenRole.PRESENTATION),
                screen("c", 3, ScreenRole.OFF)
            )
        )
        assertEquals(leadFor(state).title, companionFor(state, glyphs).title)
    }

    @Test
    fun `the button check companion carries the live reading and swaps`() {
        val reading = PadReading(held = setOf(InputButton.LB), lastPress = InputButton.LB)
        val check = ButtonCheckState(testing = true, reading = reading, swapAB = true)
        val state = SetupUiState(page = SetupPage.BUTTON_CHECK, buttonCheck = check, controllerNintendo = true)
        assertEquals(
            SetupCompanionBody.Controller(
                reading = reading,
                glyphs = glyphs,
                swapped = setOf(InputButton.A, InputButton.B),
                showsLastPress = true,
                testing = true
            ),
            bodyOf(state)
        )
    }
}
