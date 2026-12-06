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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object InstallManager {
    data class Result(
        val success: Boolean,
        val title: String,
        val message: String
    )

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
    private var job: kotlinx.coroutines.Job? = null

    @Volatile
    var cancelRequested: Boolean = false
        private set

    fun cancel() {
        if (!running) return
        cancelRequested = true
        status = "正在取消"
        job?.cancel()
        main.post {
            running = false
            progress = 0f
            status = "已取消"
            lastResult = Result(false, "已取消", "${versionId} 安装已取消")
            completedAt = System.currentTimeMillis()
        }
    }

    fun start(
        context: Context,
        version: RemoteVersion,
        type: String,
        loaderVersion: String? = null,
        instanceName: String = ""
    ): Boolean {
        if (running) return false
        val app = context.applicationContext
        running = true
        cancelRequested = false
        versionId = version.id
        installType = type
        progress = 0f
        status = "准备安装 $type"
        lastResult = null
        DownloadMonitor.reset()
        job = scope.launch {
            val result = runCatching {
                when (type) {
                    "原版" -> VersionRepository.install(app, version, instanceName) { p, s -> report(p, s) }
                    "Forge", "NeoForge" -> ForgeInstaller.install(app, version, type, loaderVersion, instanceName) { p, s ->
                        report(p, s)
                    }
                    else -> VersionRepository.installLoader(app, version, type, loaderVersion, instanceName) { p, s ->
                        report(p, s)
                    }
                }
            }
            main.post {
                if (cancelRequested) {
                    running = false
                    return@post
                }
                running = false
                if (result.isSuccess) {
                    progress = 1f
                    status = "安装完成"
                    lastResult = Result(true, "安装完成", "${version.id} · $type")
                } else {
                    val error = result.exceptionOrNull()
                    status = "安装失败"
                    lastResult = Result(false, "安装失败", error?.message ?: "未知错误")
                }
                completedAt = System.currentTimeMillis()
            }
        }
        return true
    }

    private fun report(value: Float, text: String) {
        if (!running || cancelRequested) return
        main.post {
            if (!running || cancelRequested) return@post
            progress = value.coerceIn(0f, 1f)
            status = text
        }
    }
}
