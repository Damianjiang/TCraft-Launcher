package top.tcraft.launcher

private const val LIMIT = 40

class ControlEditHistory {
    private val past = ArrayDeque<List<GameControlItem>>()
    private val future = ArrayDeque<List<GameControlItem>>()

    fun push(items: List<GameControlItem>) {
        past.addLast(items.map { it.copy() })
        while (past.size > LIMIT) past.removeFirst()
        future.clear()
    }

    fun undo(current: List<GameControlItem>): List<GameControlItem>? {
        val snapshot = past.removeLastOrNull() ?: return null
        future.addLast(current.map { it.copy() })
        return snapshot
    }

    fun redo(current: List<GameControlItem>): List<GameControlItem>? {
        val snapshot = future.removeLastOrNull() ?: return null
        past.addLast(current.map { it.copy() })
        return snapshot
    }

    fun canUndo(): Boolean = past.isNotEmpty()

    fun canRedo(): Boolean = future.isNotEmpty()

    fun clear() {
        past.clear()
        future.clear()
    }
}
