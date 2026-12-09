package top.tcraft.launcher

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

object InstallManager {
    data class Result(
        val success: Boolean,
        val title: String,
        val message: String
    )

    data class Task(
        val id: Long,
        val version: RemoteVersion,
        val type: String,
        val loaderVersion: String?,
        val instanceName: String,
        val createdAt: Long,
        val state: String = STATE_QUEUED,
        val progress: Float = 0f,
        val status: String = "等待开始",
        val result: Result? = null,
        val finishedAt: Long = 0L
    ) {
        val finished: Boolean
            get() = state == STATE_DONE || state == STATE_FAILED || state == STATE_CANCELLED
    }

    const val STATE_QUEUED = "排队中"
    const val STATE_RUNNING = "安装中"
    const val STATE_DONE = "已完成"
    const val STATE_FAILED = "失败"
    const val STATE_CANCELLED = "已取消"

    var tasks by mutableStateOf<List<Task>>(emptyList())
        private set

    var running by mutableStateOf(false)
        private set
    var versionId by mutableStateOf("")
        private set
    var installType by mutableStateOf("")
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var status by mutableStateOf("")
        private set
    var lastResult by mutableStateOf<Result?>(null)
        private set
    var completedAt by mutableLongStateOf(0L)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private var job: Job? = null
    private var nextId = 1L
    private var activeId = 0L

    @Volatile
    var cancelRequested: Boolean = false
        private set

    fun activeTask(): Task? = tasks.firstOrNull { it.id == activeId && it.state == STATE_RUNNING }
        ?: tasks.firstOrNull { it.state == STATE_RUNNING }

    fun pendingCount(): Int = tasks.count { it.state == STATE_QUEUED }

    fun cancel(taskId: Long? = null) {
        val id = taskId ?: activeId
        if (id == 0L) {
            cancelAll()
            return
        }
        val task = tasks.firstOrNull { it.id == id } ?: return
        if (task.finished) return
        if (task.state == STATE_QUEUED) {
            updateTask(id) {
                it.copy(state = STATE_CANCELLED, status = "已取消", finishedAt = System.currentTimeMillis())
            }
            lastResult = Result(false, "已取消", "${task.version.id} 已从队列移除")
            completedAt = System.currentTimeMillis()
            ensureRunningFlag()
            return
        }
        cancelRequested = true
        status = "正在取消"
        job?.cancel()
        updateTask(id) {
            it.copy(state = STATE_CANCELLED, status = "已取消", finishedAt = System.currentTimeMillis())
        }
        endActive("已取消", Result(false, "已取消", "${task.version.id} 安装已取消"))
    }

    fun cancelAll() {
        tasks.filter { !it.finished }.forEach { task ->
            if (task.state == STATE_RUNNING) {
                cancelRequested = true
                job?.cancel()
            }
            updateTask(task.id) {
                it.copy(state = STATE_CANCELLED, status = "已取消", finishedAt = System.currentTimeMillis())
            }
        }
        endActive("已取消", Result(false, "已取消", "全部安装任务已取消"))
    }

    fun clearFinished() {
        tasks = tasks.filter { !it.finished }
    }

    fun start(
        context: Context,
        version: RemoteVersion,
        type: String,
        loaderVersion: String? = null,
        instanceName: String = ""
    ): Boolean {
        val duplicate = tasks.any {
            !it.finished && it.version.id == version.id && it.type == type &&
                it.loaderVersion == loaderVersion && it.instanceName == instanceName
        }
        if (duplicate) return false
        val app = context.applicationContext
        val task = Task(
            id = nextId++,
            version = version,
            type = type,
            loaderVersion = loaderVersion,
            instanceName = instanceName,
            createdAt = System.currentTimeMillis()
        )
        tasks = tasks + task
        lastResult = null
        if (job == null) {
            running = true
            job = scope.launch { worker(app) }
        }
        return true
    }

    private suspend fun worker(context: Context) {
        while (true) {
            val next = tasks.firstOrNull { it.state == STATE_QUEUED } ?: break
            activeId = next.id
            cancelRequested = false
            main.post {
                running = true
                versionId = next.version.id
                installType = next.type
                progress = 0f
                status = "准备安装 ${next.type}"
                DownloadMonitor.reset()
                updateTask(next.id) {
                    it.copy(state = STATE_RUNNING, status = "准备安装 ${next.type}")
                }
            }
            val result = runCatching {
                when (next.type) {
                    "原版" -> VersionRepository.install(context, next.version, next.instanceName) { p, s ->
                        report(next.id, p, s)
                    }
                    "Forge", "NeoForge" -> ForgeInstaller.install(
                        context,
                        next.version,
                        next.type,
                        next.loaderVersion,
                        next.instanceName
                    ) { p, s -> report(next.id, p, s) }
                    else -> VersionRepository.installLoader(
                        context,
                        next.version,
                        next.type,
                        next.loaderVersion,
                        next.instanceName
                    ) { p, s -> report(next.id, p, s) }
                }
            }
            if (result.isSuccess) {
                val installedId = result.getOrNull()
                val instance = installedId?.let { id ->
                    InstanceStore.instances.firstOrNull { it.version == id }
                }
                if (instance != null) {
                    report(next.id, 0.995f, "补全运行库")
                    val gameRoot = File(instance.gameDir)
                    val merged = GameLauncher.loadVersionWithInheritance(gameRoot, instance.version)
                    if (merged != null) {
                        runCatching {
                            VersionRepository.repairLibraries(gameRoot, merged) { text ->
                                report(next.id, 0.997f, text)
                            }
                        }
                    }
                }
            }
            main.post {
                if (cancelRequested) {
                    updateTask(next.id) {
                        it.copy(
                            state = STATE_CANCELLED,
                            status = "已取消",
                            finishedAt = System.currentTimeMillis()
                        )
                    }
                    lastResult = Result(false, "已取消", "${next.version.id} 安装已取消")
                } else if (result.isSuccess) {
                    updateTask(next.id) {
                        it.copy(
                            state = STATE_DONE,
                            progress = 1f,
                            status = "安装完成",
                            result = Result(true, "安装完成", "${next.version.id} · ${next.type}"),
                            finishedAt = System.currentTimeMillis()
                        )
                    }
                    progress = 1f
                    status = "安装完成"
                    lastResult = Result(true, "安装完成", "${next.version.id} · ${next.type}")
                } else {
                    val error = result.exceptionOrNull()
                    val failed = Result(false, "安装失败", error?.message ?: "未知错误")
                    updateTask(next.id) {
                        it.copy(
                            state = STATE_FAILED,
                            status = "安装失败",
                            result = failed,
                            finishedAt = System.currentTimeMillis()
                        )
                    }
                    status = "安装失败"
                    lastResult = failed
                }
                completedAt = System.currentTimeMillis()
                activeId = 0L
                ensureRunningFlag()
            }
            kotlinx.coroutines.delay(80)
        }
        main.post {
            activeId = 0L
            ensureRunningFlag()
            if (!running) job = null
        }
    }

    private fun report(taskId: Long, value: Float, text: String) {
        if (cancelRequested || activeId != taskId) return
        main.post {
            if (cancelRequested || activeId != taskId) return@post
            progress = value.coerceIn(0f, 1f)
            status = text
            updateTask(taskId) {
                it.copy(progress = value.coerceIn(0f, 1f), status = text)
            }
        }
    }

    private fun endActive(statusText: String, result: Result) {
        main.post {
            progress = 0f
            status = statusText
            lastResult = result
            completedAt = System.currentTimeMillis()
            activeId = 0L
            ensureRunningFlag()
        }
    }

    private fun ensureRunningFlag() {
        val active = tasks.any { it.state == STATE_QUEUED || it.state == STATE_RUNNING }
        running = active
        if (!active && activeId == 0L) job = null
    }

    private fun updateTask(id: Long, block: (Task) -> Task) {
        tasks = tasks.map { if (it.id == id) block(it) else it }
    }
}
