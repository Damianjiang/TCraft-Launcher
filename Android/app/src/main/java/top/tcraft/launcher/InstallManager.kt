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
import top.tcraft.launcher.model.Instance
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
        val javaMajor: Int = 0,
        val resourceProject: ModrinthProject? = null,
        val resourceVersion: ResourceFileVersion? = null,
        val resourceCategory: String = "",
        val resourceTarget: String = "",
        val state: String = STATE_QUEUED,
        val progress: Float = 0f,
        val status: String = "等待开始",
        val result: Result? = null,
        val finishedAt: Long = 0L
    ) {
        val finished: Boolean
            get() = state == STATE_DONE || state == STATE_FAILED || state == STATE_CANCELLED

        val isResource: Boolean
            get() = resourceVersion != null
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

    // Java runtime downloads share this queue, so the orb and task center show them
    fun startJava(context: Context, major: Int): Boolean {
        if (tasks.any { !it.finished && it.javaMajor == major }) return false
        val app = context.applicationContext
        val task = Task(
            id = nextId++,
            version = RemoteVersion("Java $major", "runtime", "", 0L),
            type = "运行时",
            loaderVersion = null,
            instanceName = "",
            createdAt = System.currentTimeMillis(),
            javaMajor = major
        )
        tasks = tasks + task
        lastResult = null
        if (job == null) {
            running = true
            job = scope.launch { worker(app) }
        }
        return true
    }

    fun javaTask(major: Int): Task? = tasks.firstOrNull { !it.finished && it.javaMajor == major }

    // Resources (mod, modpack, pack) go through the same queue as game installs
    fun startResource(
        context: Context,
        project: ModrinthProject,
        version: ResourceFileVersion,
        category: String,
        target: String = ""
    ): Boolean {
        val duplicate = tasks.any {
            !it.finished && it.resourceProject?.id == project.id &&
                it.resourceVersion?.fileName == version.fileName
        }
        if (duplicate) return false
        val app = context.applicationContext
        val task = Task(
            id = nextId++,
            version = RemoteVersion(project.title, version.versionNumber, "", 0L),
            type = if (category == "整合包") "整合包" else category,
            loaderVersion = null,
            instanceName = target,
            createdAt = System.currentTimeMillis(),
            resourceProject = project,
            resourceVersion = version,
            resourceCategory = category,
            resourceTarget = target
        )
        tasks = tasks + task
        lastResult = null
        if (job == null) {
            running = true
            job = scope.launch { worker(app) }
        }
        return true
    }

    fun resourceTask(projectId: String, fileName: String): Task? = tasks.firstOrNull {
        !it.finished && it.resourceProject?.id == projectId && it.resourceVersion?.fileName == fileName
    }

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
                status = if (next.javaMajor > 0) "准备下载 Java ${next.javaMajor}"
                else if (next.isResource) "准备安装 ${next.resourceProject?.title.orEmpty()}"
                else "准备安装 ${next.type}"
                updateTask(next.id) {
                    it.copy(
                        state = STATE_RUNNING,
                        status = if (next.javaMajor > 0) "准备下载 Java ${next.javaMajor}"
                        else if (next.isResource) "准备安装 ${next.resourceProject?.title.orEmpty()}"
                        else "准备安装 ${next.type}"
                    )
                }
            }
            DownloadMonitor.reset()
            val result = runCatching<Any?> {
                if (next.javaMajor > 0) {
                    val ok = JreManager.ensure(
                        context,
                        next.javaMajor,
                        onProgress = { text, value -> report(next.id, value, text) },
                        isCancelled = { cancelRequested }
                    )
                    if (!ok) {
                        throw IllegalStateException(
                            if (cancelRequested) "已取消"
                            else "Java ${next.javaMajor} 下载失败，检查网络后重试"
                        )
                    }
                    JreManager.javaPath(context, next.javaMajor).absolutePath
                } else if (next.resourceVersion != null) {
                    installResource(context, next)
                } else when (next.type) {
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
                val installedId = result.getOrNull() as? String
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
                val isJava = next.javaMajor > 0
                val isResource = next.isResource
                val resourceName = next.resourceProject?.title.orEmpty()
                val doneTitle = when {
                    isJava -> "Java ${next.javaMajor} 已就绪"
                    isResource && next.resourceCategory == "整合包" -> "$resourceName 已安装"
                    isResource -> "$resourceName 已安装"
                    else -> "安装完成"
                }
                val outcome = result.getOrNull() as? String
                val doneMessage = when {
                    isJava -> "需要 Java ${next.javaMajor} 的版本现在可以启动了"
                    isResource && next.resourceCategory == "整合包" -> outcome ?: "已创建实例"
                    isResource -> "${outcome ?: next.resourceVersion?.fileName} · ${next.resourceTarget}"
                    else -> "${next.version.id} · ${next.type}"
                }
                if (cancelRequested) {
                    updateTask(next.id) {
                        it.copy(
                            state = STATE_CANCELLED,
                            status = "已取消",
                            finishedAt = System.currentTimeMillis()
                        )
                    }
                    lastResult = Result(
                        false,
                        "已取消",
                        if (isResource) "$resourceName 安装已取消"
                        else if (isJava) "Java ${next.javaMajor} 下载已取消" else "${next.version.id} 安装已取消"
                    )
                } else if (result.isSuccess) {
                    updateTask(next.id) {
                        it.copy(
                            state = STATE_DONE,
                            progress = 1f,
                            status = doneTitle,
                            result = Result(true, doneTitle, doneMessage),
                            finishedAt = System.currentTimeMillis()
                        )
                    }
                    progress = 1f
                    status = doneTitle
                    lastResult = Result(true, doneTitle, doneMessage)
                } else {
                    val error = result.exceptionOrNull()
                    val failTitle = if (isJava) "Java ${next.javaMajor} 下载失败"
                    else if (isResource) "$resourceName 安装失败" else "安装失败"
                    val failed = Result(false, failTitle, error?.message ?: "未知错误")
                    updateTask(next.id) {
                        it.copy(
                            state = STATE_FAILED,
                            status = failTitle,
                            result = failed,
                            finishedAt = System.currentTimeMillis()
                        )
                    }
                    status = failTitle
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

    // Byte counts drive progress while downloading; later phases step per callback
    // Progress never goes backwards, so a retry cannot jump the bar back
    private suspend fun installResource(context: Context, task: Task): String {
        val project = task.resourceProject ?: throw IllegalStateException("缺少资源信息")
        val version = task.resourceVersion ?: throw IllegalStateException("缺少文件信息")
        val monitor = DownloadMonitor.begin()
        var shown = 0.02f
        var lastText = task.status
        fun push(value: Float, text: String) {
            if (text.isNotBlank()) lastText = text
            shown = maxOf(shown, value).coerceIn(0f, 0.97f)
            report(task.id, shown, lastText)
        }
        val onStatus: (String) -> Unit = { text -> push(shown + 0.03f, text) }
        val onBytes: (Long, Long) -> Unit = { bytes, total ->
            DownloadMonitor.update(monitor, bytes, total)
            if (total > 0L) push(0.02f + 0.5f * (bytes.toFloat() / total), lastText)
            else push(shown, lastText)
        }
        try {
            return if (task.resourceCategory == "整合包") {
                val installed = if (project.source == "curseforge")
                    CurseForgeService.installModpack(context, project, version, onStatus, onBytes)
                else
                    ModrinthService.installModpack(context, project, version, onStatus, onBytes)
                push(0.99f, "整合包已就绪")
                installed.title
            } else {
                val target = InstanceStore.instances.firstOrNull { it.name == task.resourceTarget }
                    ?: throw IllegalStateException("实例 ${task.resourceTarget} 不存在")
                if (!File(target.gameDir).exists()) throw IllegalStateException("实例目录不存在")
                val installed = if (project.source == "curseforge")
                    CurseForgeService.installVersion(project, task.resourceCategory, version, target, onStatus, onBytes)
                else
                    ModrinthService.installVersion(project, task.resourceCategory, version, target, onStatus, onBytes)
                push(0.99f, "写入 ${installed.fileName}")
                installed.fileName
            }
        } finally {
            DownloadMonitor.finish(monitor)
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
