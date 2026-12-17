package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.EmulatorIdRekeyDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EmulatorChoiceIdBackfill @Inject constructor(
    private val emulatorDetector: EmulatorDetector,
    private val emulatorConfigDao: EmulatorConfigDao,
    private val rekeyDao: EmulatorIdRekeyDao
) {
    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            emulatorDetector.installedEmulators.collect { installed ->
                installed.forEach { emulator ->
                    val def = emulator.def
                    emulatorConfigDao.fillEmulatorId(def.packageName, def.id)
                    val previous = EmulatorRegistry.getByPackage(def.packageName)?.id
                    val saveId = SavePathRegistry.saveIdFor(def)
                    if (previous != null && previous != saveId && SavePathRegistry.getConfigIncludingUnsupported(saveId) != null) {
                        rekeyDao.rekey(previous, saveId)
                    }
                }
            }
        }
    }
}
