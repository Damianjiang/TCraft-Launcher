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

    fun supportsMobileGlues(version: String): Boolean {
        val match = versionPattern.findAll(version)
            .mapNotNull { result ->
                val major = result.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                val minor = result.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                major to minor
            }
            .firstOrNull { it.first >= 1 } ?: return false
        return match.first > 1 || (match.first == 1 && match.second >= 17)
    }

    private fun legacyVersion(version: String): Boolean = !supportsMobileGlues(version)

    fun autoFor(version: String): Int =
        if (supportsMobileGlues(version)) MOBILE_GLUES else GL4ES

    fun resolve(global: Int, followGlobal: Boolean, instance: Int, version: String): Int {
        val requested = when {
            followGlobal -> global
            instance == FOLLOW_GLOBAL -> global
            else -> instance
        }
        return when {
            requested == AUTO -> autoFor(version)
            requested == MOBILE_GLUES && !supportsMobileGlues(version) -> GL4ES
            requested in GL4ES..MOBILE_GLUES -> requested
            else -> autoFor(version)
        }
    }

    // Validate the chosen renderer against the real .so files in nativeLibraryDir and the
    // game version. An unavailable renderer degrades to GL4ES instead of mismatching lib names.
    fun resolveRenderer(context: Context, requested: Int, version: String): ResolvedRenderer {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val exists: (String) -> Boolean = { File(nativeDir, it).isFile }
        val legacy = legacyVersion(version)

        fun gl4es(downgraded: Boolean, reason: String?): ResolvedRenderer =
            if (exists(GL4ES_LIB)) ResolvedRenderer(
                GL4ES, "opengles2", SYSTEM_EGL, GL4ES_LIB, downgraded, reason
            ) else ResolvedRenderer(
                GL4ES, "opengles2", SYSTEM_EGL, GL4ES_LIB, downgraded,
                "缺少 GL4ES 渲染库（$GL4ES_LIB），请重新安装启动器"
            )

        return when (requested) {
            MOBILE_GLUES -> when {
                legacy -> gl4es(true, "该版本不支持 MobileGlues，已切换到 GL4ES")
                exists(MG_LIB) -> ResolvedRenderer(
                    MOBILE_GLUES, "opengles3_mobileglues", MG_LIB, MG_LIB, false, null
                )
                else -> gl4es(true, "缺少 MobileGlues 渲染库（$MG_LIB），已切换到 GL4ES")
            }
            VGPU -> when {
                !legacy -> gl4es(true, "VGPU 不支持该版本，已切换到 GL4ES")
                exists(VGPU_LIB) -> ResolvedRenderer(
                    VGPU, "opengles2_vgpu", SYSTEM_EGL, VGPU_LIB, false, null
                )
                else -> gl4es(true, "缺少 VGPU 渲染库（$VGPU_LIB），已切换到 GL4ES")
            }
            GL4ES -> gl4es(false, null)
            else -> resolveRenderer(context, autoFor(version), version)
        }
    }

    // Retry target: GL4ES is the widest-compatibility builtin path.
    fun fallback(context: Context, current: ResolvedRenderer): ResolvedRenderer? {
        if (current.renderer == GL4ES) return null
        val nativeDir = context.applicationInfo.nativeLibraryDir
        if (!File(nativeDir, GL4ES_LIB).isFile) return null
        return ResolvedRenderer(
            GL4ES, "opengles2", SYSTEM_EGL, GL4ES_LIB, true,
            "首选渲染器初始化失败，已自动切换到 GL4ES 重试"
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
