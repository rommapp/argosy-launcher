package com.nendo.argosy.hardware.pad

import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.util.ScreenInteractivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks for seats again at the next game launch after Argosy starts and after every sleep.
 */
@Singleton
class SeatPromptRefresh @Inject constructor(
    private val inputConfigRepository: InputConfigRepository,
    private val screenInteractivity: ScreenInteractivity
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        scope.launch {
            inputConfigRepository.markSeatsStale()
            screenInteractivity.screenOn.drop(1).filter { !it }.collect {
                inputConfigRepository.markSeatsStale()
            }
        }
    }
}
