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
            onToast("正在预读整合包", display)
            scope.launch {
                val result = runCatching { LocalModpack.readInfo(context, uri) }
                val info = result.getOrNull()
                if (info == null) {
                    showDialog(
                        TclDialog.Info(
                            "整合包读取失败",
                            result.exceptionOrNull()?.message ?: "无法读取所选文件"
                        )
                    )
                } else if (!info.valid) {
                    showDialog(TclDialog.Info("无法识别整合包", info.error))
                } else {
                    val summary = buildString {
                        append(Lang.translate("类型：")).append(info.type).append('\n')
                        append(Lang.translate("名称：")).append(info.name).append('\n')
                        append(Lang.translate("游戏版本：")).append(info.mcVersion).append('\n')
                        append(Lang.translate("加载器："))
                        append(
                            if (info.loader.isBlank()) Lang.translate("无")
                            else info.loader + " " + info.loaderVersion
                        )
                    }
                    showDialog(
                        TclDialog.Confirm(
                            "导入整合包",
                            summary + Lang.translate("\n\n是否开始安装？"),
                            "开始安装",
                            false
                        ) {
                            showDialog(
                                TclDialog.Input("输入版本名称", summary, info.name) { name ->
                                    ImportUI.begin("正在导入整合包", name)
                                    scope.launch {
                                        runCatching {
                                            LocalModpack.install(context, uri, info, name) { status, done, total ->
                                                ImportUI.progress(status, done, total)
                                            }
                                        }.onSuccess {
                                            ImportUI.finish("导入完成", "已创建实例 $it")
                                        }.onFailure {
                                            ImportUI.fail(it.message ?: "整合包安装失败")
                                        }
                                    }
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}
