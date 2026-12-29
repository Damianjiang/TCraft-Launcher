package top.tcraft.launcher

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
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

    data class SubTask(
        val name: String,
        val state: String = STATE_QUEUED,
        val progress: Float = 0f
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
        val resourceInstanceName: String = "",
        val resourceTargetDir: String = "",
        val resourceDeps: List<Pair<String, String>> = emptyList(),
        val combo: LoaderSelection? = null,
        val state: String = STATE_QUEUED,
        val progress: Float = 0f,
        val status: String = "等待开始",
        val result: Result? = null,
        val finishedAt: Long = 0L,
        val subs: List<SubTask> = emptyList()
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
    private val extraWarningsByTask = HashMap<Long, List<String>>()

    @Volatile
    var cancelRequested: Boolean = false
        private set

    @Volatile
    var lastFailedJavaMajor: Int = 0
        private set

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
        // A finished worker can still hold a job.
        if (job?.isActive != true) {
            running = true
            job = scope.launch { worker(app) }
        }
        return true
    }

    fun javaTask(major: Int): Task? = tasks.firstOrNull { !it.finished && it.javaMajor == major }

    fun startResource(
        context: Context,
        project: ModrinthProject,
        version: ResourceFileVersion,
        category: String,
        target: String = "",
        instanceName: String = "",
        resourceTargetDir: String = "",
        resourceDeps: List<Pair<String, String>> = emptyList()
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
            type = category,
            loaderVersion = null,
            instanceName = target,
            createdAt = System.currentTimeMillis(),
            resourceProject = project,
            resourceVersion = version,
            resourceCategory = category,
            resourceTarget = target.ifBlank { if (resourceTargetDir.isNotBlank()) java.io.File(resourceTargetDir).name else "" },
            resourceInstanceName = instanceName,
            resourceTargetDir = resourceTargetDir,
            resourceDeps = resourceDeps
        )
        tasks = tasks + task
        lastResult = null
        if (job?.isActive != true) {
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
    }

    fun cancelAll() {
        val active = tasks.firstOrNull { it.state == STATE_RUNNING }
        tasks.filter { it.state == STATE_QUEUED }.forEach { task ->
            updateTask(task.id) {
                it.copy(state = STATE_CANCELLED, status = "已取消", finishedAt = System.currentTimeMillis())
            }
        }
        if (active != null) {
            cancelRequested = true
            status = "正在取消"
        } else {
            lastResult = Result(false, "已取消", "全部安装任务已取消")
            completedAt = System.currentTimeMillis()
            ensureRunningFlag()
        }
    }

    fun clearFinished() {
        tasks = tasks.filter { !it.finished }
    }

    fun removeTasks(ids: Set<Long>) {
        if (ids.isEmpty()) return
        tasks = tasks.filter { it.id !in ids || !it.finished }
    }

    fun start(
        context: Context,
        version: RemoteVersion,
        type: String,
        loaderVersion: String? = null,
        instanceName: String = ""
    ): Boolean {
        val safeName = instanceName.trim()
        val duplicate = tasks.any {
            !it.finished && it.version.id == version.id && it.type == type &&
                it.loaderVersion == loaderVersion && it.instanceName == safeName
        }
        if (duplicate) return false
        val app = context.applicationContext
        val task = Task(
            id = nextId++,
            version = version,
            type = type,
            loaderVersion = loaderVersion,
            instanceName = safeName,
            createdAt = System.currentTimeMillis()
        )
        tasks = tasks + task
        lastResult = null
        if (job?.isActive != true) {
            running = true
            job = scope.launch { worker(app) }
        }
        return true
    }

    fun startCombo(
        context: Context,
        version: RemoteVersion,
        sel: LoaderSelection
    ): Boolean {
        val safeName = sel.instanceName.trim()
        val duplicate = tasks.any {
            !it.finished && it.combo != null && it.instanceName == safeName &&
                it.version.id == version.id && it.combo == sel
        }
        if (duplicate) return false
        val app = context.applicationContext
        val task = Task(
            id = nextId++,
            version = version,
            type = sel.primaryLoader(),
            loaderVersion = sel.fabric.ifBlank { sel.forge.ifBlank { sel.neoforge.ifBlank { sel.legacyFabric } } },
            instanceName = safeName,
            createdAt = System.currentTimeMillis(),
            combo = sel.copy(instanceName = safeName)
        )
        tasks = tasks + task
        lastResult = null
        if (job?.isActive != true) {
            running = true
            job = scope.launch { worker(app) }
        }
        return true
    }

    private suspend fun worker(context: Context) {
        TaskNotification.start(context)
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
                    val ok = JreManager.ensureDetailed(
                        context,
                        next.javaMajor,
                        onProgress = { text, value -> report(next.id, value, text) },
                        onDetail = javaExtractDetail(next.id, next.javaMajor),
                        isCancelled = { cancelRequested }
                    )
                    if (!ok) {
                        throw IllegalStateException(
                            if (cancelRequested) "已取消"
                            else JreManager.lastError ?: "Java ${next.javaMajor} 下载失败，检查网络后重试"
                        )
                    }
                    JreManager.javaPath(context, next.javaMajor).absolutePath
                } else if (next.resourceVersion != null) {
                    installResource(context, next)
                } else if (next.combo != null) {
                    val warnings = ArrayList<String>()
                    val vid = LoaderInstallService.install(
                        context, next.version, next.combo,
                        onProgress = { p, s -> report(next.id, p, s) },
                        onExtraWarning = { msg -> warnings.add(msg) }
                    )
                    if (warnings.isNotEmpty()) extraWarningsByTask[next.id] = warnings
                    vid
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
                    "Fabric", "LegacyFabric", "Quilt" -> VersionRepository.installLoader(
                        context,
                        next.version,
                        next.type,
                        next.loaderVersion,
                        next.instanceName
                    ) { p, s -> report(next.id, p, s) }
                    else -> throw IllegalStateException(Lang.translate("不支持的加载器：") + " " + next.type)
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
                    isResource -> "$resourceName 已安装"
                    else -> "安装完成"
                }
                val outcome = result.getOrNull() as? String
                val baseDoneMessage = when {
                    isJava -> "需要 Java ${next.javaMajor} 的版本现在可以启动了"
                    isResource && next.resourceCategory == "整合包" -> outcome ?: "已创建实例"
                    isResource -> "${outcome ?: next.resourceVersion?.fileName} · ${next.resourceTarget}"
                    else -> "${next.version.id} · ${next.type}"
                }
                val warnings = extraWarningsByTask.remove(next.id).orEmpty()
                val doneMessage = if (warnings.isEmpty()) {
                    baseDoneMessage
                } else {
                    baseDoneMessage + "\n" + warnings.joinToString("\n")
                }
                if (cancelRequested) {
                    updateTask(next.id) {
                        it.copy(
                            state = STATE_CANCELLED,
                            status = "已取消",
                            finishedAt = System.currentTimeMillis(),
                            subs = settleSubs(it.subs, STATE_CANCELLED)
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
                            finishedAt = System.currentTimeMillis(),
                            subs = settleSubs(it.subs, STATE_DONE)
                        )
                    }
                    progress = 1f
                    status = doneTitle
                    lastResult = Result(true, doneTitle, doneMessage)
                } else {
                    val error = result.exceptionOrNull()
                    if (isJava) lastFailedJavaMajor = next.javaMajor
                    val failTitle = if (isJava) "Java ${next.javaMajor} 下载失败"
                    else if (isResource) "$resourceName 安装失败" else "安装失败"
                    val failed = Result(false, failTitle, error?.message ?: "未知错误")
                    updateTask(next.id) {
                        it.copy(
                            state = STATE_FAILED,
                            status = failTitle,
                            result = failed,
                            finishedAt = System.currentTimeMillis(),
                            subs = settleSubs(it.subs, STATE_FAILED)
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
        TaskNotification.stop(context)
        main.post {
            activeId = 0L
            cancelRequested = false
            ensureRunningFlag()
            if (!running) job = null
        }
    }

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
                val url = version.downloadUrl
                if (url.isBlank()) throw IllegalStateException(Lang.translate("整合包下载地址为空"))
                val safeId = version.id.replace(Regex("[^A-Za-z0-9_-]"), "")
                val temp = File(context.cacheDir, "modpack-${project.id}-$safeId.zip")
                onStatus(Lang.translate("下载整合包文件"))
                try {
                    Downloader.fetch(
                        url = url,
                        target = temp,
                        isCancelled = { cancelRequested }
                    ) { p -> onBytes(p.bytes, p.total) }
                    onStatus(Lang.translate("解析整合包"))
                    val info = LocalModpack.readInfoFile(temp)
                    if (!info.valid) {
                        throw IllegalStateException(info.error.ifBlank { Lang.translate("无法识别整合包") })
                    }
                    if (info.unsupportedLoaders.isNotEmpty()) {
                        throw IllegalStateException(
                            Lang.translate("该整合包使用了 TCL 不支持的加载器：") +
                                info.unsupportedLoaders.joinToString(Lang.translate("、"))
                        )
                    }
                    onStatus(Lang.translate("安装整合包内容"))
                    val name = task.resourceInstanceName.trim()
                        .ifBlank { project.title.ifBlank { project.slug }.trim() }
                    val result = LocalModpack.installFile(context, temp, info, name) { status, done, total ->
                        if (total > 0) push(0.55f + 0.4f * done / total, status)
                        else onStatus(status)
                    }
                    push(0.99f, Lang.translate("整合包已就绪"))
                    result
                } finally {
                    temp.delete()
                }
            } else if (task.resourceTargetDir.isNotBlank()) {
                val targetDir = File(task.resourceTargetDir).apply { mkdirs() }
                val baseCanon = targetDir.canonicalFile
                val rawName = if (task.resourceCategory == "Mod") version.fileName.replace("~", "-") else version.fileName
                val targetFile = DownloadNaming.preferred(version.name.ifBlank { project.title }, version.versionNumber, rawName)
                    .let { ResourceFileSaver.safeFileName(it) }
                val dest = File(targetDir, targetFile)
                onStatus(Lang.translate("下载") + " $targetFile")
                if (project.source == "curseforge") {
                    CurseForgeService.downloadRaw(version.downloadUrl, dest, onBytes)
                } else {
                    ModrinthService.downloadRaw(version.downloadUrl, dest, onBytes)
                }
                var installedName = targetFile
                if (task.resourceCategory == "世界" && dest.isFile && dest.name.endsWith(".zip", true)) {
                    onStatus(Lang.translate("安装世界存档"))
                    val world = InstanceTools.installWorldArchive(dest, targetDir, project.title)
                    dest.delete()
                    installedName = world.name
                }
                if (task.resourceDeps.isNotEmpty()) {
                    val totalDeps = task.resourceDeps.size
                    for ((index, pair) in task.resourceDeps.withIndex()) {
                        val (depUrl, depRawName) = pair
                        val depName = ResourceFileSaver.safeFileName(depRawName.replace("~", "-"))
                        val depTarget = File(targetDir, depName)
                        if (depTarget.canonicalFile.parentFile != baseCanon) continue
                        if (depTarget.isFile && depTarget.length() > 0L) {
                            push(0.55f + 0.42f * (index + 1) / totalDeps, Lang.translate("前置已存在") + " " + depName)
                            continue
                        }
                        onStatus(Lang.translate("下载前置") + " $depName")
                        if (project.source == "curseforge") {
                            CurseForgeService.downloadRaw(depUrl, depTarget, null)
                        } else {
                            ModrinthService.downloadRaw(depUrl, depTarget, null)
                        }
                        push(0.55f + 0.42f * (index + 1) / totalDeps, Lang.translate("下载前置") + " $depName")
                    }
                }
                push(0.99f, Lang.translate("写入") + " $installedName")
                installedName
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

    private val countSuffix = Regex("""\s+\d+\s*/\s*\d+\s*$""")
    private val percentSuffix = Regex("""\s+\d+%\s*$""")
    private val installerLog = Regex("""^(运行 .+? 安装器)：.*$""")

    private val extractDetail = Regex("""^解压\s+(.+)$""")

    private fun stageOf(text: String): String {
        var name = percentSuffix.replace(countSuffix.replace(text.trim(), "").trim(), "").trim()
        val log = installerLog.find(name)
        if (log != null) name = log.groupValues[1]
        val detail = extractDetail.find(name)?.groupValues?.getOrNull(1).orEmpty()
        if (detail.contains("/") || detail.length > 12) name = "解压"
        return name
    }

    private fun stageProgress(text: String): Float {
        val m = Regex("""(\d+)\s*/\s*(\d+)\s*$""").find(text)
        if (m != null) {
            val done = m.groupValues[1].toLongOrNull() ?: return 0f
            val total = m.groupValues[2].toLongOrNull() ?: return 0f
            return if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
        }
        val p = Regex("""(\d+)%\s*$""").find(text)
        if (p != null) return (p.groupValues[1].toLongOrNull() ?: return 0f).toFloat() / 100f
        return 0f
    }

    private fun advanceSubs(subs: List<SubTask>, text: String): List<SubTask> {
        val name = stageOf(text)
        if (name.isBlank() || name.startsWith("准备")) return subs
        // Log lines must not create new stage rows.
        if (name.length > 24 || name.startsWith("[") || name.contains("://")) {
            val at = subs.indexOfFirst { it.state == STATE_RUNNING }
            if (at < 0) return subs
            val list = subs.toMutableList()
            list[at] = list[at].copy(progress = stageProgress(text))
            return list
        }
        val value = stageProgress(text)
        val index = subs.indexOfFirst { it.name == name }
        val list = (if (index >= 0) subs else subs + SubTask(name)).toMutableList()
        val at = if (index >= 0) index else list.lastIndex
        for (i in list.indices) {
            list[i] = when {
                i < at -> list[i].copy(state = STATE_DONE, progress = 1f)
                i == at -> list[i].copy(state = STATE_RUNNING, progress = value)
                else -> list[i].copy(state = STATE_QUEUED, progress = 0f)
            }
        }
        return list
    }

    private fun settleSubs(subs: List<SubTask>, state: String): List<SubTask> =
        subs.map { sub ->
            if (state == STATE_FAILED && sub.state == STATE_RUNNING) sub.copy(state = STATE_FAILED)
            else sub.copy(state = STATE_DONE, progress = 1f)
        }

    // Update the grey status line in place with entry count and current path;
    // keep it to one line instead of growing a scrolling log.
    private fun javaExtractDetail(taskId: Long, major: Int): (String, Long, Long) -> Unit {
        var count = 0
        var lastPath = ""
        var lastShown = 0L
        return { name, _, _ ->
            if (name.isNotBlank() && name != "解压完成") {
                count++
                lastPath = name
                val now = System.currentTimeMillis()
                if (now - lastShown >= 300L) {
                    lastShown = now
                    val path = if (lastPath.length > 36) "…" + lastPath.takeLast(35) else lastPath
                    reportStatus(taskId, "解压 Java $major · $count 项 · $path")
                }
            }
            Unit
        }
    }

    // Only the grey status text changes; stage rows (subs) are left untouched.
    private fun reportStatus(taskId: Long, text: String) {
        if (cancelRequested || activeId != taskId) return
        main.post {
            if (cancelRequested || activeId != taskId) return@post
            status = text
            updateTask(taskId) { it.copy(status = text) }
        }
    }

    private fun report(taskId: Long, value: Float, text: String) {
        if (cancelRequested || activeId != taskId) return
        main.post {
            if (cancelRequested || activeId != taskId) return@post
            progress = value.coerceIn(0f, 1f)
            status = text
            updateTask(taskId) {
                it.copy(
                    progress = value.coerceIn(0f, 1f),
                    status = text,
                    subs = advanceSubs(it.subs, text)
                )
            }
        }
    }

    private fun ensureRunningFlag() {
        val active = tasks.any { it.state == STATE_QUEUED || it.state == STATE_RUNNING }
        running = active
        if (!active && activeId == 0L) job = null
    }

    private fun updateTask(id: Long, block: (Task) -> Task) {
        val index = tasks.indexOfFirst { it.id == id }
        if (index < 0) return
        val next = tasks.toMutableList()
        next[index] = block(next[index])
        tasks = next
    }
}
