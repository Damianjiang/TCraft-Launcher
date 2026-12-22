package top.tcraft.launcher.ui.pages

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import top.tcraft.launcher.LocalModpack
import top.tcraft.launcher.Lang
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.components.ImportUI

const val MODPACK_PC_WARNING =
    "在安装前，你需要明白，绝大多数整合包都是给电脑端制作的，所以当你尝试启动时会有极大概率出现崩溃或是其他问题，这往往不是在启动器层面上能解决的问题。所以你需要自己了解相关知识后尝试自己解决，或是寻求其他人帮忙（不要询问启动器开发者！）。"

@Composable
fun rememberLocalPackImporter(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
): (Uri?) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return { uri ->
        if (uri != null) {
            val display = LocalModpack.displayName(context, uri)
            onToast(Lang.translate("正在预读整合包"), display)
            scope.launch {
                val result = runCatching { LocalModpack.readInfo(context, uri) }
                val info = result.getOrNull()
                if (info == null) {
                    showDialog(
                        TclDialog.Info(
                            Lang.translate("预读整合包失败"),
                            Lang.translate("读取整合包时出错") + "：" +
                                (result.exceptionOrNull()?.message ?: Lang.translate("未知错误"))
                        )
                    )
                } else if (!info.valid) {
                    val broken = info.error.isNotBlank() &&
                        info.error != Lang.translate("无法识别整合包格式（压缩包里没有清单文件）")
                    showDialog(
                        TclDialog.Info(
                            if (broken) Lang.translate("整合包读取失败") else Lang.translate("无法识别整合包"),
                            if (broken) info.error
                            else Lang.translate("无法从该压缩包中识别出整合包清单。\n当前支持 Modrinth (.mrpack)、CurseForge (.zip)、通用整合包与 MCBBS 格式。")
                        )
                    )
                } else {
                    val summary = buildString {
                        append(Lang.translate("类型：")).append(info.type).append('\n')
                        append(Lang.translate("名称：")).append(info.name).append('\n')
                        append(Lang.translate("游戏版本：")).append(info.mcVersion).append('\n')
                        append(Lang.translate("加载器："))
                        append(if (info.loader.isBlank()) Lang.translate("无") else info.loader + " " + info.loaderVersion)
                    }
                    if (info.unsupportedLoaders.isNotEmpty()) {
                        showDialog(
                            TclDialog.Info(
                                Lang.translate("暂不支持的加载器"),
                                Lang.translate("该整合包使用了 TCL 不支持的加载器：") +
                                    info.unsupportedLoaders.joinToString(Lang.translate("、")) +
                                    "\n" + Lang.translate("无法完成安装。")
                            )
                        )
                        return@launch
                    }
                    showDialog(
                        TclDialog.Confirm(
                            Lang.translate("导入整合包"),
                            summary + "\n\n" + Lang.translate("是否开始安装？"),
                            Lang.translate("确定"),
                            false
                        ) {
                            showDialog(
                                TclDialog.Confirm(
                                    Lang.translate("注意"),
                                    Lang.translate(MODPACK_PC_WARNING),
                                    Lang.translate("确定"),
                                    false
                                ) {
                                    showDialog(
                                        TclDialog.Input(Lang.translate("输入版本名称"), "", info.name) { name ->
                                            if (name.isBlank()) return@Input
                                            ImportUI.begin(Lang.translate("正在导入整合包"), name)
                                            scope.launch {
                                                runCatching {
                                                    LocalModpack.install(context, uri, info, name) { status, done, total ->
                                                        ImportUI.progress(status, done, total)
                                                    }
                                                }.onSuccess {
                                                    ImportUI.finish(Lang.translate("导入完成"), Lang.translate("已创建实例") + " $it")
                                                }.onFailure {
                                                    ImportUI.fail(it.message ?: Lang.translate("整合包安装失败"))
                                                }
                                            }
                                        }
                                    )
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}
