package com.nendo.argosy.libretro.slot

import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.data.model.ProfileScope
import com.nendo.argosy.data.model.ProfileTier
import com.nendo.argosy.data.model.ResolvedProfile
import com.nendo.argosy.data.model.TuningScope
import com.nendo.argosy.hardware.AutoPanel
import com.nendo.argosy.hardware.ClockLimits
import com.nendo.argosy.hardware.ClockSteps
import com.nendo.argosy.hardware.CpuGroupSteps
import com.nendo.argosy.hardware.SaveTargets
import com.nendo.argosy.hardware.TuningPanel
import com.nendo.argosy.hardware.autotune.AutoTuningStatus
import org.json.JSONArray
import org.json.JSONObject

internal object TuningWire {

    fun panel(panel: TuningPanel): String = JSONObject()
        .put("steps", steps(panel.steps))
        .put("stock", limits(panel.stock))
        .put("live", limits(panel.live))
        .putOpt("active", panel.active?.let(::resolved))
        .put("profiles", JSONArray(panel.profiles.map(::profile)))
        .putOpt("auto", panel.auto?.let(::auto))
        .putOpt("scope", panel.scope?.let(::scope))
        .toString()

    fun panel(json: String): TuningPanel = JSONObject(json).let { o ->
        TuningPanel(
            steps = steps(o.getJSONObject("steps")),
            stock = limits(o.getJSONObject("stock")),
            live = limits(o.getJSONObject("live")),
            active = o.optJSONObject("active")?.let(::resolved),
            profiles = o.getJSONArray("profiles").objects().map(::profile),
            auto = o.optJSONObject("auto")?.let(::auto),
            scope = o.optJSONObject("scope")?.let(::scope)
        )
    }

    private fun scope(scope: TuningScope): JSONObject = JSONObject()
        .put("thisGame", scope.thisGame)
        .put("sharedTier", scope.sharedTier.token)
        .putOpt("sharedName", scope.sharedName)

    private fun scope(o: JSONObject): TuningScope = TuningScope(
        thisGame = o.getBoolean("thisGame"),
        sharedTier = ProfileTier.entries.firstOrNull { it.token == o.string("sharedTier") } ?: ProfileTier.DEFAULT,
        sharedName = o.string("sharedName")
    )

    fun targets(targets: SaveTargets): String = JSONObject()
        .put("gameId", targets.scope.gameId)
        .putOpt("platformSlug", targets.scope.platformSlug)
        .putOpt("coreId", targets.scope.coreId)
        .putOpt("emulatorId", targets.scope.emulatorId)
        .putOpt("gameTitle", targets.gameTitle)
        .putOpt("coreName", targets.coreName)
        .putOpt("emulatorName", targets.emulatorName)
        .putOpt("platformName", targets.platformName)
        .toString()

    fun targets(json: String): SaveTargets = JSONObject(json).let { o ->
        SaveTargets(
            scope = ProfileScope(
                gameId = o.getLong("gameId"),
                platformSlug = o.string("platformSlug"),
                coreId = o.string("coreId"),
                emulatorId = o.string("emulatorId")
            ),
            gameTitle = o.string("gameTitle"),
            coreName = o.string("coreName"),
            emulatorName = o.string("emulatorName"),
            platformName = o.string("platformName")
        )
    }

    fun limits(limits: ClockLimits): JSONObject = JSONObject()
        .put("cpuMaxKhz", JSONArray(limits.cpuMaxKhz))
        .put("gpuMaxHz", limits.gpuMaxHz)

    fun limits(o: JSONObject): ClockLimits =
        ClockLimits(o.getJSONArray("cpuMaxKhz").ints(), o.getInt("gpuMaxHz"))

    private fun steps(steps: ClockSteps): JSONObject = JSONObject()
        .put(
            "cpuGroups",
            JSONArray(steps.cpuGroups.map { JSONObject().put("cpus", JSONArray(it.cpus)).put("stepsKhz", JSONArray(it.stepsKhz)) })
        )
        .put("gpuHz", JSONArray(steps.gpuHz))

    private fun steps(o: JSONObject): ClockSteps = ClockSteps(
        cpuGroups = o.getJSONArray("cpuGroups").objects().map {
            CpuGroupSteps(it.getJSONArray("cpus").ints(), it.getJSONArray("stepsKhz").ints())
        },
        gpuHz = o.getJSONArray("gpuHz").ints()
    )

    private fun resolved(resolved: ResolvedProfile): JSONObject = JSONObject()
        .putOpt("tier", resolved.tier?.token)
        .put("profileId", resolved.profileId)
        .putOpt("profile", resolved.profile?.let(::profile))

    private fun resolved(o: JSONObject): ResolvedProfile = ResolvedProfile(
        tier = o.string("tier")?.let { token -> ProfileTier.entries.firstOrNull { it.token == token } },
        profileId = o.getString("profileId"),
        profile = o.optJSONObject("profile")?.let(::profile)
    )

    private fun profile(profile: PerformanceProfile): JSONObject = JSONObject()
        .put("id", profile.id)
        .put("name", profile.name)
        .put("board", profile.board)
        .put("deviceModel", profile.deviceModel)
        .put("cpuMaxKhz", JSONArray(profile.cpuMaxKhz))
        .put("gpuMaxHz", profile.gpuMaxHz)
        .putOpt("performanceMode", profile.performanceMode)
        .putOpt("fanMode", profile.fanMode)
        .putOpt("fanDuty", profile.fanDuty)
        .putOpt("refreshRateHz", profile.refreshRateHz)
        .putOpt("autoTargetFps", profile.autoTargetFps)

    private fun profile(o: JSONObject): PerformanceProfile = PerformanceProfile(
        id = o.getString("id"),
        name = o.getString("name"),
        board = o.getString("board"),
        deviceModel = o.getString("deviceModel"),
        cpuMaxKhz = o.getJSONArray("cpuMaxKhz").ints(),
        gpuMaxHz = o.getInt("gpuMaxHz"),
        performanceMode = o.string("performanceMode"),
        fanMode = o.int("fanMode"),
        fanDuty = o.int("fanDuty"),
        refreshRateHz = o.int("refreshRateHz"),
        autoTargetFps = o.int("autoTargetFps")
    )

    private fun auto(auto: AutoPanel): JSONObject = JSONObject()
        .put("enabled", auto.enabled)
        .put("targetFps", auto.targetFps)
        .put("holding", auto.status.holding)
        .putOpt("fps", auto.status.fps)
        .put("cpuKhz", JSONArray(auto.status.cpuKhz.map { it ?: JSONObject.NULL }))
        .putOpt("gpuHz", auto.status.gpuHz)
        .putOpt("refreshHz", auto.status.refreshHz)
        .putOpt("contentFps", auto.contentFps)

    private fun auto(o: JSONObject): AutoPanel = AutoPanel(
        enabled = o.getBoolean("enabled"),
        targetFps = o.getInt("targetFps"),
        contentFps = o.int("contentFps"),
        status = AutoTuningStatus(
            holding = o.getBoolean("holding"),
            fps = if (o.isNull("fps")) null else o.getDouble("fps"),
            cpuKhz = o.getJSONArray("cpuKhz").let { array -> List(array.length()) { if (array.isNull(it)) null else array.getInt(it) } },
            gpuHz = if (o.isNull("gpuHz")) null else o.getLong("gpuHz"),
            refreshHz = o.int("refreshHz")
        )
    )

    private fun JSONObject.string(key: String): String? = if (isNull(key)) null else getString(key)

    private fun JSONObject.int(key: String): Int? = if (isNull(key)) null else getInt(key)

    private fun JSONArray.ints(): List<Int> = List(length()) { getInt(it) }

    private fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
}
