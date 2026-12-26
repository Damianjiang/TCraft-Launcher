package top.tcraft.launcher

import android.content.Context
import java.io.File

object RendererPolicy {
    const val GL4ES = 0
    const val VGPU = 1
    const val MOBILE_GLUES = 2
    const val AUTO = -1
    const val FOLLOW_GLOBAL = -2

    val GLOBAL_OPTIONS = listOf(MOBILE_GLUES, GL4ES, VGPU)
    val INDEPENDENT_OPTIONS = listOf(AUTO, MOBILE_GLUES, GL4ES, VGPU)
    const val KEY_VERSION_ADAPT = "LaunchRendererVersionAdapt"
    const val KEY_MG_MIN_MINOR = "LaunchRendererMgMinMinor"
    const val VGPU_MAX_MINOR = 16
    // GL4ES tops out at 1.21.4.
    const val GL4ES_MAX_MINOR = 4
    val MG_MIN_OPTIONS = listOf(14, 16, 17, 18, 20, 21)

    const val GL4ES_LIB = "libgl4es_114.so"
    const val VGPU_LIB = "libvgpu.so"
    const val MG_LIB = "libmobileglues.so"
    const val SYSTEM_EGL = "libEGL.so"

    private val versionPattern = Regex("(\\d+)\\.(\\d+)")

    data class ResolvedRenderer(
        val renderer: Int,
        val pojavId: String,
        val eglName: String,
        val glName: String,
        val downgraded: Boolean,
        val reason: String?
    ) {
        val isMg: Boolean get() = renderer == MOBILE_GLUES
    }

    fun versionAdaptEnabled(): Boolean = LauncherPrefs.settingBool(KEY_VERSION_ADAPT, true)

    fun mobileGluesMinMinor(): Int = LauncherPrefs.settingInt(KEY_MG_MIN_MINOR, 17).coerceIn(8, 40)

    private fun versionParts(version: String): Pair<Int, Int>? = versionPattern.findAll(version)
        .mapNotNull { result ->
            val major = result.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val minor = result.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            major to minor
        }
        .firstOrNull { it.first >= 1 }

    fun supportsMobileGlues(version: String): Boolean {
        val match = versionParts(version) ?: return false
        return match.first > 1 || (match.first == 1 && match.second >= mobileGluesMinMinor())
    }

    private fun vgpuSupported(version: String): Boolean {
        val match = versionParts(version) ?: return false
        return match.first == 1 && match.second <= VGPU_MAX_MINOR
    }

    fun incompatibleReason(renderer: Int, version: String): String? = when (renderer) {
        MOBILE_GLUES -> if (supportsMobileGlues(version)) null else "MobileGlues 不支持该游戏版本"
        VGPU -> if (vgpuSupported(version)) null else "VGPU 只支持 1.$VGPU_MAX_MINOR 及以下版本"
        else -> null
    }

    fun autoFor(version: String): Int = when {
        supportsMobileGlues(version) -> MOBILE_GLUES
        vgpuSupported(version) -> VGPU
        else -> GL4ES
    }

    fun resolve(global: Int, followGlobal: Boolean, instance: Int, version: String): Int {
        val requested = when {
            followGlobal -> global
            instance == FOLLOW_GLOBAL -> global
            else -> instance
        }
        return when {
            requested == AUTO -> autoFor(version)
            versionAdaptEnabled() && incompatibleReason(requested, version) != null -> autoFor(version)
            requested in GL4ES..MOBILE_GLUES -> requested
            else -> autoFor(version)
        }
    }

    fun resolveRenderer(context: Context, requested: Int, version: String): ResolvedRenderer {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val exists: (String) -> Boolean = { File(nativeDir, it).isFile }

        fun gl4es(downgraded: Boolean, reason: String?): ResolvedRenderer =
            if (exists(GL4ES_LIB)) ResolvedRenderer(
                GL4ES, "opengles2", SYSTEM_EGL, GL4ES_LIB, downgraded, reason
            ) else ResolvedRenderer(
                GL4ES, "opengles2", SYSTEM_EGL, GL4ES_LIB, downgraded,
                "缺少 GL4ES 渲染库（$GL4ES_LIB），请重新安装启动器"
            )

        return when (requested) {
            MOBILE_GLUES -> when {
                !supportsMobileGlues(version) -> gl4es(true, "该版本不支持 MobileGlues，已切换到 GL4ES")
                exists(MG_LIB) -> ResolvedRenderer(
                    MOBILE_GLUES, "opengles3_mobileglues", MG_LIB, MG_LIB, false, null
                )
                else -> gl4es(true, "缺少 MobileGlues 渲染库（$MG_LIB），已切换到 GL4ES")
            }
            VGPU -> when {
                !vgpuSupported(version) -> gl4es(true, "VGPU 不支持该版本，已切换到 GL4ES")
                exists(VGPU_LIB) -> ResolvedRenderer(
                    VGPU, "opengles2_vgpu", SYSTEM_EGL, VGPU_LIB, false, null
                )
                else -> gl4es(true, "缺少 VGPU 渲染库（$VGPU_LIB），已切换到 GL4ES")
            }
            GL4ES -> gl4es(false, null)
            else -> resolveRenderer(context, autoFor(version), version)
        }
    }

    // Never fall back to a renderer below the running game version.
    fun fallback(context: Context, current: ResolvedRenderer, version: String): ResolvedRenderer? {
        if (current.renderer == GL4ES) return null
        val parts = versionParts(version)
        if (parts != null && parts.first == 1 && parts.second > GL4ES_MAX_MINOR) return null
        val nativeDir = context.applicationInfo.nativeLibraryDir
        if (!File(nativeDir, GL4ES_LIB).isFile) return null
        return ResolvedRenderer(
            GL4ES, "opengles2", SYSTEM_EGL, GL4ES_LIB, true,
            "首选渲染器初始化失败，下次启动可改用 GL4ES"
        )
    }

    fun label(renderer: Int): String = when (renderer) {
        GL4ES -> "GL4ES（内置）"
        VGPU -> "VGPU（内置）"
        MOBILE_GLUES -> "MobileGlues（内置）"
        AUTO -> "自动选择"
        FOLLOW_GLOBAL -> "跟随全局"
        else -> "自动选择"
    }

    fun libraryName(renderer: Int): String? = when (renderer) {
        GL4ES -> GL4ES_LIB
        VGPU -> VGPU_LIB
        MOBILE_GLUES -> MG_LIB
        else -> null
    }

    fun isBuiltInAvailable(context: Context, renderer: Int): Boolean {
        val name = libraryName(renderer) ?: return false
        return File(context.applicationInfo.nativeLibraryDir, name).isFile
    }

    fun globalLabel(renderer: Int): String = when (renderer) {
        GL4ES -> "GL4ES（内置）"
        VGPU -> "VGPU（内置）"
        else -> "MobileGlues（内置）"
    }

    fun instanceLabel(renderer: Int): String = when (renderer) {
        GL4ES -> "GL4ES（内置）"
        VGPU -> "VGPU（内置）"
        MOBILE_GLUES -> "MobileGlues（内置）"
        FOLLOW_GLOBAL -> "跟随全局"
        else -> "自动选择（按版本）"
    }
}
