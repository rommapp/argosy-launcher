package com.nendo.argosy.data.repository

object AppListFilter {

    fun isListed(app: InstalledApp, visibleSystemApps: Set<String>): Boolean =
        !app.isSystemApp || app.packageName in visibleSystemApps

    fun listedThenSystem(
        apps: List<InstalledApp>,
        visibleSystemApps: Set<String>,
        appOrder: List<String>
    ): List<InstalledApp> {
        val (listed, system) = apps.partition { isListed(it, visibleSystemApps) }
        return ordered(listed, appOrder) + ordered(system, appOrder)
    }

    fun ordered(apps: List<InstalledApp>, appOrder: List<String>): List<InstalledApp> {
        if (appOrder.isEmpty()) return apps
        val orderMap = appOrder.withIndex().associate { it.value to it.index }
        return apps.sortedWith(
            compareBy(
                { orderMap[it.packageName] ?: Int.MAX_VALUE },
                { it.label.lowercase() }
            )
        )
    }
}
