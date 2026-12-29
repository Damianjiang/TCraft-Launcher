package top.tcraft.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import top.tcraft.launcher.ui.theme.ThemePresets
import top.tcraft.launcher.ui.theme.applyBackgroundColorful
import top.tcraft.launcher.ui.theme.applyComponentOpacity
import top.tcraft.launcher.ui.theme.applyThemeColor
import top.tcraft.launcher.ui.theme.applyThemePreset

object LauncherPrefs {
    const val LEGAL_VERSION = "2026-12-04"
    const val TERMS_URL = "https://damianjiang.github.io/TCraft-Launcher/wiki/legal/terms.html"
    const val PRIVACY_URL = "https://damianjiang.github.io/TCraft-Launcher/wiki/legal/privacy.html"
    const val DOCS_URL = "https://damianjiang.github.io/TCraft-Launcher/wiki/"

    private lateinit var sp: SharedPreferences

    var appContext: Context? = null
        private set

    var themeIndex by mutableIntStateOf(23)
        private set
    var componentOpacity by mutableFloatStateOf(50f)
        private set
    var windowOpacity by mutableFloatStateOf(100f)
        private set
    var colorfulBackground by mutableStateOf(true)
        private set
    var menuAnimation by mutableStateOf(true)
        private set
    var animSpeed by mutableIntStateOf(100)
        private set
    var fontScale by mutableIntStateOf(100)
        private set
    var jankGuard by mutableStateOf(true)
        private set
    var maxFps by mutableIntStateOf(0)
        private set
    var listButtonsAlways by mutableStateOf(false)
        private set
    var accountBadge by mutableStateOf(true)
        private set
    var titleBarHeight by mutableIntStateOf(48)
        private set
    var titleLeft by mutableStateOf(false)
        private set
    var logoType by mutableIntStateOf(1)
        private set
    var logoText by mutableStateOf("TCL")
        private set
    var menuOpacity by mutableIntStateOf(100)
        private set
    var customHue by mutableIntStateOf(210)
        private set
    var customSat by mutableIntStateOf(72)
        private set
    var customLight by mutableIntStateOf(55)
        private set
    var customDelta by mutableIntStateOf(20)
        private set
    var darkMode by mutableIntStateOf(0)
        private set

    var legalAcceptedVersion by mutableStateOf("")
        private set
    var setupCompleted by mutableStateOf(false)
        private set

    var fullscreen by mutableStateOf(true)
        private set
    var orientation by mutableIntStateOf(2)
        private set
    var keepScreenOn by mutableStateOf(false)
        private set
    var cutoutMode by mutableIntStateOf(0)
        private set
    var notchSafe by mutableStateOf(false)
        private set
    var sidebarSide by mutableIntStateOf(0)
        private set
    var haptics by mutableStateOf(false)
        private set
    var appScale by mutableIntStateOf(100)
        private set

    private val extraSettings = mutableStateMapOf<String, Any>()

    var launchCount by mutableIntStateOf(0)
        private set
    var hiddenThemesUnlocked by mutableStateOf("")
        private set

    fun isReady(): Boolean = ::sp.isInitialized

    fun init(context: Context) {
        appContext = context.applicationContext
        sp = context.applicationContext.getSharedPreferences("tcl_launcher", Context.MODE_PRIVATE)
        themeIndex = sp.getInt("UiThemePreset", 23)
        componentOpacity = sp.getInt("UiComponentOpacity", 50).toFloat()
        windowOpacity = sp.getInt("UiLauncherTransparent", 100).toFloat()
        colorfulBackground = sp.getBoolean("UiBackgroundColorful", true)
        menuAnimation = sp.getBoolean("UiMenuAnimation", true)
        animSpeed = sp.getInt("UiAnimSpeed", 100)
        fontScale = sp.getInt("UiFontScale", 100).coerceIn(75, 150)
        jankGuard = sp.getBoolean("SystemJankGuard", true)
        maxFps = sp.getInt("UiMaxFps", 0)
        listButtonsAlways = sp.getBoolean("UiListButtonsAlwaysShow", false)
        accountBadge = sp.getBoolean("UiTitleAccountBadge", true)
        titleBarHeight = sp.getInt("UiTitleBarHeight", 48)
        titleLeft = sp.getBoolean("UiTitleLeft", false)
        logoType = sp.getInt("UiLogoType", 1)
        logoText = sp.getString("UiLogoText", "TCL") ?: "TCL"
        menuOpacity = sp.getInt("UiMenuOpacity", 100)
        darkMode = sp.getInt("UiDarkMode", 0).coerceIn(0, 2)
        legalAcceptedVersion = sp.getString("LegalAcceptedVersion", "") ?: ""
        setupCompleted = sp.getBoolean("SetupCompleted", false)
        fullscreen = sp.getBoolean("MobileFullscreen", true)
        orientation = sp.getInt("MobileOrientation", 2)
        keepScreenOn = sp.getBoolean("MobileKeepScreenOn", false)
        cutoutMode = sp.getInt("MobileCutoutMode", 0)
        notchSafe = sp.getBoolean("MobileNotchSafe", false)
        sidebarSide = sp.getInt("MobileSidebarSide", 0).coerceIn(0, 2)
        haptics = sp.getBoolean("MobileHaptics", false)
        appScale = sp.getInt("MobileAppScale", 100).coerceIn(75, 125)
        launchCount = sp.getInt("LaunchCount", 0)
        hiddenThemesUnlocked = sp.getString("UiThemeUnlocked", "") ?: ""
        extraSettings.clear()
        sp.all.forEach { (key, value) ->
            if (value != null) extraSettings[key] = value
        }

        if (!sp.getBoolean("RendererDefaultMigrated", false)) {
            val current = if (sp.contains("LaunchAdvanceRenderer")) {
                sp.getInt("LaunchAdvanceRenderer", RendererPolicy.GL4ES)
            } else {
                null
            }
            if (current == null || current == RendererPolicy.GL4ES) {
                extraSettings["LaunchAdvanceRenderer"] = RendererPolicy.MOBILE_GLUES
                save {
                    putInt("LaunchAdvanceRenderer", RendererPolicy.MOBILE_GLUES)
                    putBoolean("RendererDefaultMigrated", true)
                }
            } else {
                save { putBoolean("RendererDefaultMigrated", true) }
            }
        }

        if (!sp.getBoolean("DownloadThreadsBoosted", false)) {
            val current = sp.getString("SystemMaxThreads", "16")
            if (current == null || current == "16") {
                extraSettings["SystemMaxThreads"] = "48"
                save {
                    putString("SystemMaxThreads", "48")
                    putBoolean("DownloadThreadsBoosted", true)
                }
            } else {
                save { putBoolean("DownloadThreadsBoosted", true) }
            }
        }

        if (!sp.getBoolean("LanguageFollowSystemMigrated", false)) {
            val current = if (sp.contains("SystemLanguage")) sp.getInt("SystemLanguage", 3) else 3
            val target = if (current == 0) 3 else current
            extraSettings["SystemLanguage"] = target
            save {
                putInt("SystemLanguage", target)
                putBoolean("LanguageFollowSystemMigrated", true)
            }
        }

        if (themeIndex == 14) {
            customHue = sp.getInt("UiLauncherHue", 210)
            customSat = sp.getInt("UiLauncherSat", 72)
            customLight = sp.getInt("UiLauncherLight", 55)
            customDelta = sp.getInt("UiLauncherDelta", 20)
            applyThemeColor(
                top.tcraft.launcher.ui.theme.hsl(customHue.toFloat(), customSat.toFloat(), customLight.toFloat()),
                titleHueOffset = customDelta.toFloat()
            )
        } else {
            applyThemePreset(themeIndex.coerceIn(ThemePresets.indices))
        }
        applyComponentOpacity(componentOpacity / 100f)
        applyBackgroundColorful(colorfulBackground)
        top.tcraft.launcher.ui.theme.applyDarkMode(isDarkUi())
    }

    fun isDarkUi(): Boolean {
        if (darkMode == 1) return false
        if (darkMode == 2) return true
        val mode = appContext?.resources?.configuration?.uiMode ?: return false
        return mode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    fun refreshSystemDarkMode() {
        if (darkMode == 0) top.tcraft.launcher.ui.theme.applyDarkMode(isDarkUi())
    }

    private fun save(block: SharedPreferences.Editor.() -> Unit) {
        if (!::sp.isInitialized) return
        val editor = sp.edit()
        editor.block()
        editor.apply()
    }

    fun settingInt(key: String, fallback: Int): Int = (extraSettings[key] as? Int) ?: fallback

    fun settingBool(key: String, fallback: Boolean): Boolean =
        (extraSettings[key] as? Boolean) ?: fallback

    fun settingString(key: String, fallback: String = ""): String =
        (extraSettings[key] as? String) ?: fallback

    fun pairedSettingInt(pcKey: String, legacyKey: String, fallback: Int): Int =
        (extraSettings[pcKey] as? Int ?: extraSettings[legacyKey] as? Int ?: fallback)

    fun setPairedSettingInt(pcKey: String, legacyKey: String, value: Int) {
        setSetting(pcKey, value)
        setSetting(legacyKey, value)
    }

    fun setSetting(key: String, value: Any, sync: Boolean = false) {
        // Floats are persisted as Int.
        val stored: Any = if (value is Float) value.toInt() else value
        extraSettings[key] = stored
        when (key) {
            "MobileNotchSafe" -> notchSafe = stored as? Boolean ?: notchSafe
            "MobileSidebarSide" -> sidebarSide = (stored as? Int ?: sidebarSide).coerceIn(0, 2)
            "UiFontScale" -> {
                fontScale = (stored as? Int ?: 100).coerceIn(75, 150)
                TclFonts.reloadFontScale()
            }
            "SystemJankGuard" -> {
                jankGuard = stored as? Boolean ?: true
                LauncherPerformance.setJankEnabled(jankGuard)
            }
            "UiMaxFps" -> maxFps = stored as? Int ?: 0
        }
        val write: SharedPreferences.Editor.() -> Unit = {
            when (stored) {
                is Int -> putInt(key, stored)
                is Boolean -> putBoolean(key, stored)
                is String -> putString(key, stored)
            }
        }
        if (sync) {
            if (!::sp.isInitialized) return
            val editor = sp.edit()
            editor.write()
            editor.commit()
        } else {
            save(write)
        }
    }

    // Main-process cache cannot see :game writes.
    @Suppress("DEPRECATION")
    fun syncFromDisk() {
        val ctx = appContext ?: return
        if (!::sp.isInitialized) return
        val fresh = ctx.getSharedPreferences("tcl_launcher", Context.MODE_MULTI_PROCESS)
        fresh.all.forEach { (key, value) ->
            if (value != null) extraSettings[key] = value
        }
        fontScale = settingInt("UiFontScale", 100).coerceIn(75, 150)
        jankGuard = settingBool("SystemJankGuard", true)
        maxFps = settingInt("UiMaxFps", 0)
    }

    fun updateNotchSafe(value: Boolean) {
        notchSafe = value
        extraSettings["MobileNotchSafe"] = value
        save { putBoolean("MobileNotchSafe", value) }
    }

    fun updateSidebarSide(value: Int) {
        sidebarSide = value.coerceIn(0, 2)
        extraSettings["MobileSidebarSide"] = sidebarSide
        save { putInt("MobileSidebarSide", sidebarSide) }
    }

    fun updateAppScale(value: Int) {
        appScale = value.coerceIn(75, 125)
        save { putInt("MobileAppScale", appScale) }
    }

    fun snapshot(): Map<String, *> {
        if (!::sp.isInitialized) return emptyMap<String, Any?>()
        return sp.all
    }

    private fun resetValues(defaults: Map<String, Any>) {
        defaults.forEach { (key, value) -> extraSettings[key] = value }
        save {
            defaults.forEach { (key, value) ->
                when (value) {
                    is Int -> putInt(key, value)
                    is Boolean -> putBoolean(key, value)
                    is String -> putString(key, value)
                    else -> Unit
                }
            }
        }
    }

    fun resetSection(section: String) {
        when (section) {
            "launch" -> resetValues(LAUNCH_DEFAULTS)
            "link" -> resetValues(LINK_DEFAULTS)
            "ui" -> resetUi()
            "system" -> resetValues(SYSTEM_DEFAULTS)
            "java" -> resetValues(JAVA_DEFAULTS)
            "log" -> resetValues(LOG_DEFAULTS)
            "network" -> resetValues(NETWORK_DEFAULTS)
            "mobile" -> resetMobile()
        }
    }

    fun resetAllSettings() {
        resetUi()
        resetMobile()
        resetValues(LAUNCH_DEFAULTS + LINK_DEFAULTS + SYSTEM_DEFAULTS + JAVA_DEFAULTS + LOG_DEFAULTS + NETWORK_DEFAULTS)
    }

    fun updateTheme(index: Int) {
        if (!isThemeUnlocked(index)) return
        themeIndex = index.coerceIn(ThemePresets.indices)
        if (themeIndex == 14) {
            applyThemeColor(
                top.tcraft.launcher.ui.theme.hsl(customHue.toFloat(), customSat.toFloat(), customLight.toFloat()),
                titleHueOffset = customDelta.toFloat()
            )
        } else {
            applyThemePreset(themeIndex)
        }
        save { putInt("UiThemePreset", themeIndex) }
    }

    fun updateDarkMode(mode: Int) {
        darkMode = mode.coerceIn(0, 2)
        top.tcraft.launcher.ui.theme.applyDarkMode(isDarkUi())
        save { putInt("UiDarkMode", darkMode) }
    }

    fun updateCustomTheme(hue: Int, sat: Int, light: Int, delta: Int = customDelta) {
        customHue = hue.coerceIn(0, 360)
        customSat = sat.coerceIn(0, 100)
        customLight = light.coerceIn(0, 100)
        customDelta = delta.coerceIn(0, 180)
        if (themeIndex == 14) {
            applyThemeColor(
                top.tcraft.launcher.ui.theme.hsl(customHue.toFloat(), customSat.toFloat(), customLight.toFloat()),
                titleHueOffset = customDelta.toFloat()
            )
        }
        save {
            putInt("UiLauncherHue", customHue)
            putInt("UiLauncherSat", customSat)
            putInt("UiLauncherLight", customLight)
            putInt("UiLauncherDelta", customDelta)
        }
    }

    fun updateComponentOpacity(value: Float) {
        componentOpacity = value.coerceIn(0f, 100f)
        applyComponentOpacity(componentOpacity / 100f)
        save { putInt("UiComponentOpacity", componentOpacity.toInt()) }
    }

    fun updateWindowOpacity(value: Float) {
        windowOpacity = value.coerceIn(40f, 100f)
        save { putInt("UiLauncherTransparent", windowOpacity.toInt()) }
    }

    fun updateColorfulBackground(value: Boolean) {
        colorfulBackground = value
        applyBackgroundColorful(value)
        save { putBoolean("UiBackgroundColorful", value) }
    }

    fun updateMenuAnimation(value: Boolean) {
        menuAnimation = value
        save { putBoolean("UiMenuAnimation", value) }
    }

    fun updateAnimSpeed(value: Int) {
        animSpeed = value.coerceIn(0, 200)
        extraSettings["UiAnimSpeed"] = animSpeed
        save { putInt("UiAnimSpeed", animSpeed) }
    }

    fun updateFontScale(value: Int) {
        fontScale = value.coerceIn(75, 150)
        extraSettings["UiFontScale"] = fontScale
        TclFonts.reloadFontScale()
        save { putInt("UiFontScale", fontScale) }
    }

    fun updateJankGuard(value: Boolean) {
        jankGuard = value
        extraSettings["SystemJankGuard"] = value
        LauncherPerformance.setJankEnabled(value)
        save { putBoolean("SystemJankGuard", value) }
    }

    fun updateMaxFps(value: Int) {
        maxFps = value
        extraSettings["UiMaxFps"] = value
        save { putInt("UiMaxFps", value) }
    }

    fun updateListButtonsAlways(value: Boolean) {
        listButtonsAlways = value
        save { putBoolean("UiListButtonsAlwaysShow", value) }
    }

    fun updateAccountBadge(value: Boolean) {
        accountBadge = value
        save { putBoolean("UiTitleAccountBadge", value) }
    }

    fun updateTitleBarHeight(value: Int) {
        titleBarHeight = value.coerceIn(40, 64)
        save { putInt("UiTitleBarHeight", titleBarHeight) }
    }

    fun updateTitleLeft(value: Boolean) {
        titleLeft = value
        save { putBoolean("UiTitleLeft", value) }
    }

    fun updateLogoType(value: Int) {
        logoType = value.coerceIn(0, 3)
        save { putInt("UiLogoType", logoType) }
    }

    fun updateLogoText(value: String) {
        logoText = value.take(18)
        save { putString("UiLogoText", logoText) }
    }

    fun updateMenuOpacity(value: Int) {
        menuOpacity = value.coerceIn(0, 100)
        save { putInt("UiMenuOpacity", menuOpacity) }
    }

    fun acceptLegal() {
        legalAcceptedVersion = LEGAL_VERSION
        save { putString("LegalAcceptedVersion", LEGAL_VERSION) }
    }

    fun legalNeedsAcceptance(): Boolean = legalAcceptedVersion != LEGAL_VERSION

    fun completeSetup() {
        setupCompleted = true
        save { putBoolean("SetupCompleted", true) }
    }

    fun updateFullscreen(value: Boolean) {
        fullscreen = value
        save { putBoolean("MobileFullscreen", value) }
    }

    fun updateOrientation(value: Int) {
        orientation = value.coerceIn(0, 2)
        save { putInt("MobileOrientation", orientation) }
    }

    fun updateKeepScreenOn(value: Boolean) {
        keepScreenOn = value
        save { putBoolean("MobileKeepScreenOn", value) }
    }

    fun updateHaptics(value: Boolean) {
        haptics = value
        save { putBoolean("MobileHaptics", value) }
    }

    fun addLaunch() {
        launchCount += 1
        if (launchCount % 99 == 0) unlockNextHiddenTheme()
        save { putInt("LaunchCount", launchCount) }
    }

    fun launchesToNextUnlock(): Int {
        if (unlockedHiddenCount() >= hiddenThemeCount()) return 0
        val used = launchCount % 99
        return if (used == 0) 99 else 99 - used
    }

    fun nextHiddenThemeName(): String {
        val unlocked = hiddenThemesUnlocked.split(",").filter { it.isNotBlank() }.toSet()
        return ThemePresets.withIndex().firstOrNull { it.value.hidden && it.index.toString() !in unlocked }
            ?.value?.name ?: ""
    }

    private fun unlockNextHiddenTheme() {
        val unlocked = hiddenThemesUnlocked.split(",").filter { it.isNotBlank() }.toMutableSet()
        val next = ThemePresets.withIndex().firstOrNull {
            it.value.hidden && it.index.toString() !in unlocked
        } ?: return
        unlocked.add(next.index.toString())
        hiddenThemesUnlocked = unlocked.joinToString(",")
        save { putString("UiThemeUnlocked", hiddenThemesUnlocked) }
    }

    fun isThemeUnlocked(index: Int): Boolean {
        if (!ThemePresets[index].hidden) return true
        return hiddenThemesUnlocked.split(",").contains(index.toString())
    }

    fun hiddenThemeCount(): Int = ThemePresets.count { it.hidden }

    fun unlockedHiddenCount(): Int {
        val set = hiddenThemesUnlocked.split(",").filter { it.isNotBlank() }.toSet()
        return ThemePresets.withIndex().count { it.value.hidden && set.contains(it.index.toString()) }
    }

    fun resetUi() {
        themeIndex = 23
        componentOpacity = 50f
        windowOpacity = 100f
        colorfulBackground = true
        menuAnimation = true
        animSpeed = 100
        fontScale = 100
        jankGuard = true
        maxFps = 0
        listButtonsAlways = false
        accountBadge = true
        titleBarHeight = 48
        titleLeft = false
        logoType = 1
        logoText = "TCL"
        menuOpacity = 100
        customHue = 210
        customSat = 72
        customLight = 55
        customDelta = 20
        darkMode = 0
        applyThemePreset(themeIndex)
        applyComponentOpacity(componentOpacity / 100f)
        applyBackgroundColorful(true)
        top.tcraft.launcher.ui.theme.applyDarkMode(isDarkUi())
        extraSettings["UiFontScale"] = 100
        extraSettings["SystemJankGuard"] = true
        extraSettings["UiMaxFps"] = 0
        TclFonts.reloadFontScale()
        LauncherPerformance.setJankEnabled(true)
        save {
            putInt("UiThemePreset", themeIndex)
            putInt("UiComponentOpacity", 50)
            putInt("UiLauncherTransparent", 100)
            putBoolean("UiBackgroundColorful", true)
            putBoolean("UiMenuAnimation", true)
            putInt("UiAnimSpeed", 100)
            putInt("UiFontScale", 100)
            putBoolean("SystemJankGuard", true)
            putInt("UiMaxFps", 0)
            putBoolean("UiListButtonsAlwaysShow", false)
            putBoolean("UiTitleAccountBadge", true)
            putInt("UiTitleBarHeight", 48)
            putBoolean("UiTitleLeft", false)
            putInt("UiLogoType", 1)
            putString("UiLogoText", "TCL")
            putInt("UiMenuOpacity", 100)
            putInt("UiLauncherHue", 210)
            putInt("UiLauncherSat", 72)
            putInt("UiLauncherLight", 55)
            putInt("UiLauncherDelta", 20)
            putInt("UiDarkMode", 0)
        }
    }

    fun resetMobile() {
        fullscreen = true
        orientation = 2
        keepScreenOn = false
        cutoutMode = 0
        notchSafe = false
        sidebarSide = 0
        haptics = false
        appScale = 100
        save {
            putBoolean("MobileFullscreen", true)
            putInt("MobileOrientation", 2)
            putBoolean("MobileKeepScreenOn", false)
            putInt("MobileCutoutMode", 0)
            putBoolean("MobileNotchSafe", false)
            putInt("MobileSidebarSide", 0)
            putBoolean("MobileHaptics", false)
            putInt("MobileAppScale", 100)
        }
    }

    private val LAUNCH_DEFAULTS = mapOf(
        "LaunchIsolation" to 4,
        "LaunchWindowTitle" to "",
        "LaunchCustomInfo" to "TCL",
        "LaunchVisibility" to 5,
        "LaunchPriority" to 1,
        "LaunchWindowType" to 1,
        "LaunchRamType" to 0,
        // Default to the 256MB floor; a 4096MB default would kill a 2GB
        // device before the auto value is applied.
        "LaunchRamMax" to 256,
        "LaunchRamMin" to 0,
        "LaunchOptimizeRam" to true,
        "LaunchJvmArgs" to "",
        "LaunchGameArgs" to "",
        "LaunchPreCommand" to "",
        "LaunchPreCommandWait" to true,
        "LaunchJavaPath" to "",
        // Default to "don't specify" so the JRE8 VM uses its own collector;
        // no GC flag is injected unless the user configures one.
        "LaunchAdvanceGC" to 3,
        "LaunchIpStack" to 1,
        "LaunchAdvanceClasspathHead" to "",
        "LaunchAdvanceLockMemory" to false,
        "LaunchCrashAnalysis" to true,
        // Desktop parity: off by default, the launcher process stays alive.
        "SystemPerformanceMode" to false,
        "LaunchAdvanceRenderer" to RendererPolicy.MOBILE_GLUES,
        "LaunchGamepadSensitivity" to 100,
        "LaunchTouchOpacity" to 100,
        "LaunchLookSensitivity" to 100
    )

    private val LINK_DEFAULTS = mapOf(
        "LinkCustomPeer" to "",
        "LinkPeer" to 0,
        "LinkRelayCount" to 2,
    )

    private val SYSTEM_DEFAULTS = mapOf(
        "SystemDownloadSource" to 2,
        "SystemVersionSource" to 0,
        "SystemBmclRoot" to "",
        "GameRoot" to "",
        "SystemDownloadMode" to 0,
        "SystemMaxThreads" to "48",
        "SystemSpeedLimit" to "",
        "SystemTaskNotification" to true,
        "ToolDownloadMod" to 0,
        "SystemToolDownloadMod" to 0,
        "ToolModLocalNameStyle" to 0,
        "SystemToolModLocalNameStyle" to 0,
        "ToolDownloadTranslateV2" to 0,
        "SystemToolDownloadTranslateV2" to 0,
        "SystemCurseKey" to "",
        "SystemLanguage" to 3,
        "SystemDebugMode" to false,
        "SystemLowMemoryMode" to "auto",
        "CheckUpdateOnStartup" to true,
        "ToolHelpChinese" to true
    )

    private val JAVA_DEFAULTS = mapOf(
        "JavaRuntimes" to "",
        "JavaDefaultPath" to "",
        "LaunchJavaPath" to ""
    )

    private val LOG_DEFAULTS = mapOf(
        "SystemDebugMode" to false,
        "UiLogWrap" to true,
        "UiLogLevel" to 0
    )

    private val NETWORK_DEFAULTS = mapOf(
        "SystemDownloadSource" to 2,
        "SystemHttpProxyType" to 1,
        "SystemHttpProxyHost" to "",
        "SystemHttpProxyPort" to "7890",
        "SystemHttpProxyUser" to "",
        "SystemHttpProxyPass" to "",
        "SystemHttpProxyForGame" to false,
        "SystemNetworkTimeout" to "15",
        "AutoResolveModDependencies" to true,
        "AutoCheckZhEngine" to true,
        "CheckUpdateOnStartup" to true
    )
}
