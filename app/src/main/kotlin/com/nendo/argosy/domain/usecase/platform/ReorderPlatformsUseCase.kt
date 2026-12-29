package com.nendo.argosy.domain.usecase.platform

import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.domain.usecase.home.HomeSectionsUseCase
import javax.inject.Inject

/**
 * Orders the platforms of the Library. Home keeps the order it had.
 */
class ReorderPlatformsUseCase @Inject constructor(
    private val platformRepository: PlatformRepository,
    private val appPreferencesRepository: AppPreferencesRepository,
    private val homeSections: HomeSectionsUseCase
) {
    suspend operator fun invoke(orderedPlatformIds: List<Long>): Boolean {
        homeSections.settle()
        if (!platformRepository.applyPlatformOrder(orderedPlatformIds)) return false
        appPreferencesRepository.setPlatformOrderCustomised()
        return true
    }
}
