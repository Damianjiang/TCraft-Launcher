package top.tcraft.launcher

object FavoriteBatch {
    fun addAll(items: List<FavoriteItem>) {
        FavoriteStore.addAll(items)
    }

    fun removeAll(ids: List<String>) {
        FavoriteStore.removeAll(ids)
    }
}
