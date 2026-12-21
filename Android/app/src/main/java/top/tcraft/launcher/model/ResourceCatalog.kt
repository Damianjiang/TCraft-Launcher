package top.tcraft.launcher.model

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
    val installedAt: Long = 0L,
    val customIcon: String = ""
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
    val xuid: String = "",
    val skin: String = ""
)

object ResourceCatalog {
    val categories = listOf(
        "Mod", "整合包", "数据包", "资源包", "光影包", "世界", "收藏夹"
    )
}
