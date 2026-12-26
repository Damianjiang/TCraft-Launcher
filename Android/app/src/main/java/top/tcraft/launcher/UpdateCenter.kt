package top.tcraft.launcher

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object UpdateCenter {
    enum class Phase { IDLE, CHECKING, AVAILABLE, DOWNLOADING, READY, LATEST, ERROR }

    var visible by mutableStateOf(false)
        private set
    var phase by mutableStateOf(Phase.IDLE)
        private set
    var info by mutableStateOf<ApkUpdater.Info?>(null)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var speed by mutableLongStateOf(0L)
        private set
    var connections by mutableIntStateOf(0)
        private set
    var message by mutableStateOf("")
        private set
    var usingCache by mutableStateOf(false)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var appContext: Context? = null
    private var job: Job? = null
    private var apkFile: File? = null

    @Volatile
    private var cancelRequested = false

    @Volatile
    private var startupChecked = false

    fun startup(context: Context) {
        if (startupChecked) return
        startupChecked = true
        if (!LauncherPrefs.settingBool("CheckUpdateOnStartup", false)) return
        if (GameRunState.marked(context)) return
        check(context, manual = false)
    }

    // Game launch must not race a silent update check for CPU, network and memory.
    fun suspendForGame() {
        startupChecked = true
        ApkUpdater.suspendChecks()
        if (phase == Phase.CHECKING && !visible) {
            job?.cancel()
            job = null
            phase = Phase.IDLE
            message = ""
        }
    }

    fun check(context: Context, manual: Boolean) {
        val ctx = context.applicationContext
        appContext = ctx
        if (!manual && GameRunState.marked(ctx)) return
        if (phase == Phase.CHECKING) {
            if (manual) visible = true
            return
        }
        if (phase == Phase.DOWNLOADING && !cancelRequested) {
            if (manual) visible = true
            return
        }
        if (manual) {
            ApkUpdater.resumeChecks()
            visible = true
            phase = Phase.CHECKING
            message = Lang.translate("正在检查更新…")
        }
        job?.cancel()
        job = scope.launch {
            val result = withContext(Dispatchers.IO) { ApkUpdater.check(ctx, !manual) }
            result.onSuccess { found ->
                info = found
                if (!found.newer) {
                    phase = Phase.LATEST
                    message = Lang.translate("已是最新版本")
                    visible = manual
                    return@onSuccess
                }
                if (!manual && found.tag == ApkUpdater.ignoredTag()) {
                    phase = Phase.IDLE
                    visible = false
                    return@onSuccess
                }
                val cached = withContext(Dispatchers.IO) { ApkUpdater.cachedApk(ctx, found) }
                apkFile = cached
                usingCache = cached != null
                phase = if (cached != null) Phase.READY else Phase.AVAILABLE
                message = if (cached != null) {
                    Lang.translate("安装包已缓存，可直接安装")
                } else {
                    Lang.translate("发现新版本")
                }
                visible = true
            }.onFailure { error ->
                phase = Phase.ERROR
                message = error.message ?: Lang.translate("无法连接 GitHub")
                visible = manual
            }
        }
    }

    fun download() {
        val ctx = appContext ?: return
        val target = info ?: return
        val url = target.apkUrl
        if (url == null) {
            MiscService.openUrl(ctx, target.pageUrl)
            return
        }
        cancelRequested = false
        progress = 0f
        speed = 0L
        connections = 0
        phase = Phase.DOWNLOADING
        visible = true
        message = Lang.translate("正在下载安装包…")
        job?.cancel()
        job = scope.launch {
            val result = withContext(Dispatchers.IO) {
                ApkUpdater.download(
                    ctx,
                    target,
                    onProgress = { percent, bytesPerSec, links ->
                        progress = percent
                        speed = bytesPerSec
                        connections = links
                    },
                    isCancelled = { cancelRequested }
                )
            }
            speed = 0L
            connections = 0
            if (cancelRequested) {
                cancelRequested = false
                phase = if (apkFile != null) Phase.READY else Phase.AVAILABLE
                message = Lang.translate("已取消下载")
                return@launch
            }
            result.onSuccess { file ->
                apkFile = file
                usingCache = false
                phase = Phase.READY
                message = Lang.translate("下载完成，请安装")
            }.onFailure { error ->
                phase = Phase.ERROR
                message = error.message ?: Lang.translate("安装包下载失败")
            }
        }
    }

    fun redownload() {
        val ctx = appContext ?: return
        scope.launch {
            withContext(Dispatchers.IO) { ApkUpdater.deleteCached(ctx) }
            apkFile = null
            usingCache = false
            download()
        }
    }

    fun install(): Boolean {
        val ctx = appContext ?: return false
        val file = apkFile ?: return false
        val ok = ApkUpdater.install(ctx, file)
        if (ok) {
            visible = false
            phase = Phase.IDLE
        }
        return ok
    }

    fun ignore(): String {
        val tag = info?.tag.orEmpty()
        if (tag.isNotBlank()) ApkUpdater.ignoreTag(tag)
        dismiss()
        return tag
    }

    fun openDownloadPage() {
        val ctx = appContext ?: return
        val url = info?.pageUrl?.takeIf { it.isNotBlank() }
            ?: "https://github.com/Damianjiang/TCraft-Launcher/releases"
        MiscService.openUrl(ctx, url)
    }

    fun dismiss() {
        if (phase == Phase.DOWNLOADING) cancelRequested = true
        visible = false
        if (phase != Phase.DOWNLOADING) phase = Phase.IDLE
    }

    fun retry() {
        val ctx = appContext ?: return
        check(ctx, manual = true)
    }
}
