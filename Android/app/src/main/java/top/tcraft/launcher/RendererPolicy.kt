package top.tcraft.launcher

object RendererPolicy {
    const val GL4ES = 0
    const val VGPU = 1
    const val MOBILE_GLUES = 2
    const val AUTO = -1
    const val FOLLOW_GLOBAL = -2

    val GLOBAL_OPTIONS = listOf(MOBILE_GLUES, GL4ES, VGPU)
    val INSTANCE_OPTIONS = listOf(FOLLOW_GLOBAL, AUTO, MOBILE_GLUES, GL4ES, VGPU)
    val INDEPENDENT_OPTIONS = listOf(AUTO, MOBILE_GLUES, GL4ES, VGPU)

    private val versionPattern = Regex("(\\d+)\\.(\\d+)")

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

    fun label(renderer: Int): String = when (renderer) {
        GL4ES -> "GL4ES"
        VGPU -> "VGPU"
        MOBILE_GLUES -> "MobileGlues"
        AUTO -> "自动选择"
        FOLLOW_GLOBAL -> "跟随全局"
        else -> "自动选择"
    }

    fun globalLabel(renderer: Int): String = when (renderer) {
        GL4ES -> "GL4ES（兼容优先）"
        VGPU -> "VGPU（实验）"
        else -> "MobileGlues（默认）"
    }

    fun instanceLabel(renderer: Int): String = when (renderer) {
        GL4ES -> "GL4ES（兼容优先）"
        VGPU -> "VGPU（实验）"
        MOBILE_GLUES -> "MobileGlues（默认）"
        FOLLOW_GLOBAL -> "跟随全局"
        else -> "自动选择（按版本）"
    }
}
