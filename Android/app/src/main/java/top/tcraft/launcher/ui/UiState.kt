package top.tcraft.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf

data class ToastMsg(
    val id: Long,
    val title: String,
    val sub: String = "",
    val type: Int = 0,
    val durationMs: Int = 2600,
    val pulse: Int = 0
)

sealed class TclDialog {
    data object AddAccount : TclDialog()
    data object MsLoginInfo : TclDialog()
    data object OfflineLogin : TclDialog()
    data class YggdrasilLogin(val server: String = "https://littleskin.cn/api/yggdrasil") : TclDialog()
    data object NideLogin : TclDialog()
    data class Info(val title: String, val message: String) : TclDialog()
    data class CustomCard(
        val maxWidth: Int = 460,
        val content: @Composable ((close: () -> Unit) -> Unit)
    ) : TclDialog()
    data class Confirm(
        val title: String,
        val message: String,
        val confirmText: String = "确定",
        val danger: Boolean = false,
        val onConfirm: () -> Unit
    ) : TclDialog()
    data class Input(
        val title: String,
        val hint: String,
        val initial: String,
        val onConfirm: (String) -> Unit
    ) : TclDialog()
    data class Choice(
        val title: String,
        val options: List<String>,
        val selected: Int,
        val onPick: (Int) -> Unit
    ) : TclDialog()
    data class FileBrowser(val title: String, val root: String) : TclDialog()
    data class CrashReport(val summary: String, val report: String) : TclDialog()
    data object GlueSettings : TclDialog()
    data class ErrorReport(
        val title: String,
        val summary: String,
        val detail: String,
        val onRetry: () -> Unit
    ) : TclDialog()
}

class UiController {
    var toasts by mutableStateOf<List<ToastMsg>>(emptyList())
        private set
    var dialog by mutableStateOf<TclDialog?>(null)
    var eggEffect by mutableStateOf<Int?>(null)
        private set
    private var seq = 0L

    fun egg(effect: Int) {
        eggEffect = effect
    }

    fun clearEgg() {
        eggEffect = null
    }

    fun toast(title: String, sub: String = "", type: Int = 0) {
        val duplicate = toasts.firstOrNull { it.title == title && it.sub == sub }
        seq += 1
        if (duplicate != null) {
            toasts = toasts.filterNot { it.id == duplicate.id } +
                duplicate.copy(pulse = duplicate.pulse + 1)
            return
        }
        val chars = (title.length + sub.length).coerceIn(5, 23)
        val message = ToastMsg(seq, title, sub, type, 800 + chars * 180)
        toasts = (toasts + message).takeLast(4)
    }

    fun dismissToast(id: Long) {
        toasts = toasts.filterNot { it.id == id }
    }

    fun show(dialog: TclDialog) {
        this.dialog = dialog
    }

    fun close() {
        dialog = null
    }
}

val LocalUi = staticCompositionLocalOf<UiController> { error("UiController not provided") }
