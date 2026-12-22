package top.tcraft.launcher.ui

import top.tcraft.launcher.LauncherPrefs

private val setupHiddenFlags = mapOf(
    "launch" to "UiHiddenSetupLaunch",
    "link" to "UiHiddenSetupLink",
    "ui" to "UiHiddenSetupUi",
    "system" to "UiHiddenSetupSystem"
)

fun setupSectionHidden(key: String): Boolean {
    val flag = setupHiddenFlags[key] ?: return false
    return LauncherPrefs.settingBool(flag, false)
}
