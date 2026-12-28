package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.EmulatorSetupCheck
import com.nendo.argosy.data.emulator.LaunchProgressTracker
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.savepath.SaveFolderMismatchCheck
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.repository.HardcoreResolutionChoice
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.domain.model.LaunchPromptOption
import com.nendo.argosy.domain.model.LaunchStep
import com.nendo.argosy.domain.model.SnapshotConflictChoice
import com.nendo.argosy.domain.model.SyncProgress
import com.nendo.argosy.domain.usecase.game.LaunchSaveAnswer
import com.nendo.argosy.domain.usecase.game.LaunchWithSyncUseCase
import com.nendo.argosy.domain.usecase.game.LocalModifiedChoice
import com.nendo.argosy.domain.usecase.game.ResolveLaunchSaveConflictUseCase
import javax.inject.Inject

/**
 * Brings a game's save up to date before it starts, and asks the player whatever that needs.
 */
class LaunchSaveStep @Inject constructor(
    private val emulatorResolver: EmulatorResolver,
    private val emulatorSetupCheck: EmulatorSetupCheck,
    private val saveFolderMismatchCheck: SaveFolderMismatchCheck,
    private val launchWithSyncUseCase: LaunchWithSyncUseCase,
    private val resolveLaunchSaveConflict: ResolveLaunchSaveConflictUseCase
) {
    /**
     * Whose save to sync, and how. [isSyncOn] is the player's setting. [skipsSync] still prepares
     * the save on this device.
     */
    data class Target(
        val game: GameEntity,
        val version: SaveVersion,
        val emulatorPackage: String?,
        val isSyncOn: Boolean,
        val channelName: String? = null,
        val skipsSync: Boolean = false
    )

    /**
     * What the player answered, or null when the launch was cancelled. A server that can't be
     * reached doesn't stop it.
     */
    suspend fun run(ticket: LaunchProgressTracker.Ticket, target: Target): List<LaunchSaveAnswer>? {
        val game = target.game
        val emulatorPackage = target.emulatorPackage
        val emulatorId = emulatorPackage?.let { emulatorResolver.resolveEmulatorId(it) }
        val canSync = !target.version.isUnknownToRomM && game.isServerBacked && emulatorId != null &&
            SavePathRegistry.canSyncWithSettings(emulatorId, target.isSyncOn, game.platformSlug)
        android.util.Log.d(TAG, "emulatorPackage=$emulatorPackage, emulatorId=$emulatorId, canSync=$canSync")

        if (canSync && !emulatorSetUpOrPlayAnyway(ticket, emulatorId, emulatorPackage, game)) return null
        if (canSync && !saveFolderSettled(ticket, game.platformSlug, emulatorId, emulatorPackage)) return null
        if (canSync) ticket.step(LaunchStep.Save(SyncProgress.PreLaunch.CheckingSave(target.channelName)))

        val answers = mutableListOf<LaunchSaveAnswer>()
        launchWithSyncUseCase.invokeWithProgress(target.version, target.channelName, target.skipsSync).collect { progress ->
            if (canSync && progress != SyncProgress.Skipped && progress != SyncProgress.Idle) {
                when (progress) {
                    is SyncProgress.HardcoreConflict -> askHardcore(ticket, progress)?.let(answers::add)
                    is SyncProgress.LocalModified -> askLocalModified(ticket, progress)?.let(answers::add)
                    else -> ticket.step(LaunchStep.Save(progress))
                }
            }
        }
        if (ticket.isCancelled) return null

        answers.forEach { answer ->
            android.util.Log.d(TAG, "Save conflict answered: $answer")
            resolveLaunchSaveConflict(target.version, emulatorId, answer)
        }
        return answers.takeUnless { ticket.isCancelled }
    }

    private suspend fun emulatorSetUpOrPlayAnyway(
        ticket: LaunchProgressTracker.Ticket,
        emulatorId: String?,
        emulatorPackage: String?,
        game: GameEntity
    ): Boolean {
        val missing = emulatorSetupCheck.missing(
            emulatorId, emulatorPackage, game.localPath, game.platformId, game.platformSlug
        ) ?: return true
        val emulatorName = emulatorNameFor(emulatorId ?: return true, emulatorPackage) ?: return true
        val question = LaunchStep.EmulatorSetup(
            kind = missing.question,
            emulatorName = emulatorName,
            folder = missing.folder,
            options = listOf(LaunchPromptOption.START_GAME)
        )
        return ticket.askEmulatorSetup(question)
    }

    private fun emulatorNameFor(emulatorId: String, emulatorPackage: String?): String? =
        emulatorPackage?.let(emulatorResolver::displayNameFor) ?: EmulatorRegistry.getById(emulatorId)?.displayName

    private suspend fun saveFolderSettled(
        ticket: LaunchProgressTracker.Ticket,
        platformSlug: String,
        emulatorId: String?,
        emulatorPackage: String?
    ): Boolean {
        if (emulatorId == null) return true
        val mismatch = saveFolderMismatchCheck.find(platformSlug, emulatorId, emulatorPackage) ?: return true
        val emulatorName = emulatorNameFor(emulatorId, emulatorPackage) ?: return true
        val question = LaunchStep.SaveFolderMismatch(
            emulatorName = emulatorName,
            chosenFolder = mismatch.chosenFolder,
            reportedFolder = mismatch.reportedFolder,
            options = listOf(LaunchPromptOption.USE_EMULATOR_SAVE_FOLDER, LaunchPromptOption.KEEP_CHOSEN_SAVE_FOLDER)
        )
        return when (ticket.askSaveFolder(question)) {
            LaunchPromptOption.USE_EMULATOR_SAVE_FOLDER -> {
                saveFolderMismatchCheck.useReported(mismatch)
                true
            }
            LaunchPromptOption.KEEP_CHOSEN_SAVE_FOLDER -> {
                saveFolderMismatchCheck.keepChosen(mismatch)
                true
            }
            else -> false
        }
    }

    private suspend fun askHardcore(
        ticket: LaunchProgressTracker.Ticket,
        conflict: SyncProgress.HardcoreConflict
    ): LaunchSaveAnswer? {
        val choice = when (ticket.ask(conflict, HARDCORE_CONFLICT_OPTIONS)) {
            LaunchPromptOption.KEEP_HARDCORE -> HardcoreResolutionChoice.KEEP_HARDCORE
            LaunchPromptOption.DOWNGRADE_TO_CASUAL -> HardcoreResolutionChoice.DOWNGRADE_TO_CASUAL
            LaunchPromptOption.SKIP_HARDCORE_SAVE -> HardcoreResolutionChoice.KEEP_LOCAL
            else -> return null
        }
        return LaunchSaveAnswer.Hardcore(conflict, choice)
    }

    private suspend fun askLocalModified(
        ticket: LaunchProgressTracker.Ticket,
        conflict: SyncProgress.LocalModified
    ): LaunchSaveAnswer? {
        if (conflict.snapshotConflict) {
            val choice = when (ticket.ask(conflict, SNAPSHOT_CONFLICT_OPTIONS)) {
                LaunchPromptOption.KEEP_MINE -> SnapshotConflictChoice.MINE
                LaunchPromptOption.TAKE_THEIRS -> SnapshotConflictChoice.THEIRS
                LaunchPromptOption.BRANCH_LOCAL -> SnapshotConflictChoice.BRANCH
                LaunchPromptOption.REVERT_LOCAL -> SnapshotConflictChoice.REVERT
                else -> return null
            }
            return LaunchSaveAnswer.Snapshot(conflict, choice)
        }
        val options = when {
            conflict.noEmulatorUser -> NO_EMULATOR_USER_OPTIONS
            conflict.restoreFailed -> RESTORE_FAILED_OPTIONS
            else -> LOCAL_MODIFIED_OPTIONS
        }
        val choice = when (ticket.ask(conflict, options)) {
            LaunchPromptOption.APPLY_LOCAL -> LocalModifiedChoice.KEEP_LOCAL
            LaunchPromptOption.RESTORE_SERVER -> LocalModifiedChoice.RESTORE_SELECTED
            LaunchPromptOption.LAUNCH_WITHOUT_SYNC -> LocalModifiedChoice.LAUNCH_WITHOUT_SYNC
            else -> return null
        }
        return LaunchSaveAnswer.LocalModified(conflict, choice)
    }

    private companion object {
        const val TAG = "LaunchSaveStep"
        val HARDCORE_CONFLICT_OPTIONS = listOf(
            LaunchPromptOption.KEEP_HARDCORE,
            LaunchPromptOption.DOWNGRADE_TO_CASUAL,
            LaunchPromptOption.SKIP_HARDCORE_SAVE
        )
        val LOCAL_MODIFIED_OPTIONS = listOf(
            LaunchPromptOption.APPLY_LOCAL,
            LaunchPromptOption.RESTORE_SERVER
        )
        val RESTORE_FAILED_OPTIONS = listOf(
            LaunchPromptOption.RESTORE_SERVER,
            LaunchPromptOption.LAUNCH_WITHOUT_SYNC
        )
        val NO_EMULATOR_USER_OPTIONS = listOf(
            LaunchPromptOption.LAUNCH_WITHOUT_SYNC
        )
        val SNAPSHOT_CONFLICT_OPTIONS = listOf(
            LaunchPromptOption.KEEP_MINE,
            LaunchPromptOption.TAKE_THEIRS,
            LaunchPromptOption.BRANCH_LOCAL,
            LaunchPromptOption.REVERT_LOCAL
        )
    }
}
