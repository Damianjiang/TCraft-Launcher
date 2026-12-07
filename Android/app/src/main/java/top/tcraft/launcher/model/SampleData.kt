package top.tcraft.launcher.model

import androidx.compose.ui.graphics.Color
import top.tcraft.launcher.R

data class Instance(
    val name: String,
    val version: String,
    val loader: String,
    val icon: Int,
    val lastPlayed: String,
    val favorite: Boolean = false,
    val subtitle: String = "",
    val gameDir: String = "",
    val collection: String = "",
    val colorTag: Int = 0,
    val installedAt: Long = 0L
)

data class McVersion(
    val id: String,
    val type: String,
    val time: String,
    val lore: String,
    val snapshot: Boolean = false
)

data class ResourceItem(
    val title: String,
    val author: String,
    val downloads: String,
    val desc: String,
    val color: Color,
    val icon: Int
)

data class ModItem(
    val name: String,
    val fileName: String,
    val size: String,
    val enabled: Boolean,
    val icon: Int
)

data class SaveItem(
    val name: String,
    val version: String,
    val time: String,
    val size: String,
    val icon: Int
)

data class AccountItem(
    val name: String,
    val loginType: String,
    val online: Boolean = false,
    val userType: String = "offline",
    val uuid: String = "",
    val server: String = "",
    val accessToken: String = "",
    val clientToken: String = "",
    val refreshToken: String = "",
    val xuid: String = ""
)

object SampleData {
    val instances = listOf(
        Instance(
            name = "1.21.11",
            version = "1.21.11",
            loader = "原版",
            icon = R.drawable.grass,
            lastPlayed = "2026/11/14 13:47",
            subtitle = "已安装版本"
        ),
        Instance(
            name = "1.21.1-Fabric",
            version = "1.21.1",
            loader = "Fabric",
            icon = R.drawable.fabric,
            lastPlayed = "2026/11/10 20:32",
            subtitle = "已安装版本，1 个 Mod"
        ),
        Instance(
            name = "TCraft",
            version = "1.21.11",
            loader = "Fabric",
            icon = R.drawable.commandblock,
            lastPlayed = "2026/11/02 18:05",
            favorite = true,
            subtitle = "已安装版本，整合包"
        )
    )

    val latestVersions = listOf(
        McVersion("26.3", "release", "2026/09/15 11:23", "最新正式版，发布于 2026/09/15 11:23"),
        McVersion("26.4-snapshot-8", "snapshot", "2026/11/10 14:20", "最新预览版，发布于 2026/11/10 14:20", true)
    )

    val releaseVersions = listOf(
        McVersion("1.21.11", "release", "2026/10/02 10:12", "发布于 2026/10/02 10:12"),
        McVersion("1.21.10", "release", "2026/09/18 09:40", "发布于 2026/09/18 09:40"),
        McVersion("1.21.9", "release", "2026/09/04 16:22", "发布于 2026/09/04 16:22"),
        McVersion("1.21.8", "release", "2026/08/21 11:05", "发布于 2026/08/21 11:05"),
        McVersion("1.21.1", "release", "2026/08/08 14:31", "发布于 2026/08/08 14:31"),
        McVersion("1.20.6", "release", "2026/04/29 10:00", "发布于 2026/04/29 10:00")
    )

    val snapshotVersions = listOf(
        McVersion("26.4-snapshot-8", "snapshot", "2026/11/10 14:20", "发布于 2026/11/10 14:20", true),
        McVersion("26.4-snapshot-7", "snapshot", "2026/11/03 14:11", "发布于 2026/11/03 14:11", true),
        McVersion("26.4-snapshot-6", "snapshot", "2026/10/27 13:58", "发布于 2026/10/27 13:58", true)
    )

    val oldVersions = listOf(
        McVersion("1.12.2", "old", "2017/09/18 12:00", "远古版本"),
        McVersion("1.8.9", "old", "2015/12/09 12:00", "远古版本"),
        McVersion("1.7.10", "old", "2014/06/26 12:00", "远古版本")
    )

    val aprilVersions = listOf(
        McVersion("26w14a", "april", "2026/04/01 00:00", "愚人节版本", true),
        McVersion("25w14craftmine", "april", "2025/04/01 00:00", "愚人节版本", true)
    )

    val mods = listOf(
        ModItem("Sodium", "sodium-fabric-0.6.9.jar", "1.2 MB", true, R.drawable.goldblock),
        ModItem("Iris Shaders", "iris-fabric-1.8.1.jar", "2.6 MB", true, R.drawable.optifabric),
        ModItem("Fabric API", "fabric-api-0.115.0.jar", "1.8 MB", true, R.drawable.fabric),
        ModItem("Zoomify", "zoomify-2.14.2.jar", "186 KB", false, R.drawable.anvil),
        ModItem("Mod Menu", "modmenu-11.0.3.jar", "724 KB", true, R.drawable.cobblestone)
    )

    val saves = listOf(
        SaveItem("新的世界", "1.21.11", "2026/11/14 13:47", "38.6 MB", R.drawable.grass),
        SaveItem("创造测试", "1.21.11", "2026/11/12 21:18", "12.4 MB", R.drawable.grasspath),
        SaveItem("TCraft 生存服", "1.21.1", "2026/11/02 18:05", "104 MB", R.drawable.goldblock)
    )

    val accounts = listOf(
        AccountItem("Damian2012", "离线登录", false, "offline", "4f1b9a7c2d6e4b8a9c0d1e2f3a4b5c6d"),
        AccountItem("Steve", "正版登录", true, "msa", "069a79f444e94726a5befca90e38aaf5"),
        AccountItem("Alex", "第三方登录", true, "legacy", "8b2c4d6e8f0a1b3c5d7e9f2a4b6c8d0e", "https://littleskin.cn/api/yggdrasil")
    )

    val resourceCategories = listOf(
        "Mod", "整合包", "数据包", "资源包", "光影包", "世界", "收藏夹"
    )

    val resources = mapOf(
        "Mod" to listOf(
            ResourceItem("Sodium", "CaffeineMC", "48.2M", "现代渲染优化，大幅提升帧率。", Color(0xFF4C8BF5), R.drawable.goldblock),
            ResourceItem("Fabric API", "FabricMC", "112M", "大部分 Fabric Mod 的前置依赖。", Color(0xFF8A7B2F), R.drawable.fabric),
            ResourceItem("Iris Shaders", "IrisShaders", "31.7M", "兼容 OptiFine 光影包的现代光影加载器。", Color(0xFF7A54D6), R.drawable.optifabric),
            ResourceItem("JEI", "mezz", "88.4M", "物品与合成配方查询。", Color(0xFFD97A45), R.drawable.anvil),
            ResourceItem("Create", "simibubi", "26.9M", "机械动力，建造自动化工厂。", Color(0xFFE8871E), R.drawable.cobblestone),
            ResourceItem("Xaero's Minimap", "xaero96", "54.1M", "小地图与路径点。", Color(0xFF2BA55C), R.drawable.grasspath)
        ),
        "整合包" to listOf(
            ResourceItem("Fabulously Optimized", "FTB", "18.3M", "轻量优化整合包，开箱即用。", Color(0xFF4C8BF5), R.drawable.commandblock),
            ResourceItem("All the Mods 10", "ATM Team", "9.8M", "大型科技魔法整合包。", Color(0xFF8A7B2F), R.drawable.goldblock),
            ResourceItem("Better MC", "Luna Pixel", "7.2M", "冒险向整合包，新增结构与生物。", Color(0xFF2BA55C), R.drawable.grass)
        ),
        "数据包" to listOf(
            ResourceItem("Terralith", "Starmute", "6.1M", "重写主世界地形生成。", Color(0xFF2BA55C), R.drawable.grass),
            ResourceItem("Vanilla Tweaks", "Xisumavoid", "5.4M", "原版向实用数据包合集。", Color(0xFF8A7B2F), R.drawable.commandblock)
        ),
        "资源包" to listOf(
            ResourceItem("Faithful 32x", "Faithful Team", "12.8M", "原版风格 32x 材质。", Color(0xFFD97A45), R.drawable.cobblestone),
            ResourceItem("Stay True", "Fred", "4.6M", "清新自然的原版增强材质。", Color(0xFF2BA55C), R.drawable.grass)
        ),
        "光影包" to listOf(
            ResourceItem("Complementary", "EminGT", "8.9M", "高质量综合光影。", Color(0xFF7357C8), R.drawable.optifabric),
            ResourceItem("BSL Shaders", "capttatsu", "7.1M", "柔和的光照与体积云。", Color(0xFFE8871E), R.drawable.goldblock)
        ),
        "世界" to listOf(
            ResourceItem("空岛生存", "TCraft", "1.2M", "经典空岛地图，含任务书。", Color(0xFF4C8BF5), R.drawable.egg),
            ResourceItem("跑酷地图", "Parkour Team", "860K", "30 关极限跑酷。", Color(0xFFE05A8A), R.drawable.grasspath)
        ),
        "收藏夹" to listOf(
            ResourceItem("Sodium", "CaffeineMC", "48.2M", "现代渲染优化，大幅提升帧率。", Color(0xFF4C8BF5), R.drawable.goldblock),
            ResourceItem("Terralith", "Starmute", "6.1M", "重写主世界地形生成。", Color(0xFF2BA55C), R.drawable.grass)
        )
    )

    val news = listOf(
        Triple("Minecraft 26.3 正式版发布", "2026/09/15", "新版本加入了重新设计的地形生成与生物群系，并同步更新了启动器版本清单。"),
        Triple("Minecraft Live 2026 回顾", "2026/10/04", "开发者分享了接下来的更新路线，包括新的武器与结构。"),
        Triple("启动器 1.3.87 更新", "2026/11/28", "修复下载页选择版本后开始下载按钮不显示的问题。")
    )
}
