@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package top.tcraft.launcher.ui.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.tcraft.launcher.Inspection
import top.tcraft.launcher.Lang
import top.tcraft.launcher.PluginException
import top.tcraft.launcher.PluginHttp
import top.tcraft.launcher.PluginLimits
import top.tcraft.launcher.PluginStore
import top.tcraft.launcher.PortableCommand
import top.tcraft.launcher.PortablePlugin
import top.tcraft.launcher.PortablePlugins
import top.tcraft.launcher.TemplateCtx
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.EmptyHint
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.KVRow
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.Tag
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclInputField
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.tclText
import java.io.File
import top.tcraft.launcher.ui.components.TclExpand

@Composable
fun PluginManagerPage(
    onSection: (String) -> Unit,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reloadTick by remember { mutableIntStateOf(0) }
    var expandedId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadTick) {
        withContext(Dispatchers.IO) { PortablePlugins.reload(context) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val inspection = runCatching { PortablePlugins.inspect(context, uri) }
            inspection.onFailure { showPluginFailure(showDialog, it) }.onSuccess { insp ->
                if (insp.replaces) {
                    showDialog(
                        TclDialog.Confirm(
                            Lang.translate("覆盖安装插件"),
                            Lang.translate("已存在同 id 插件，导入后将覆盖旧版本。"),
                            Lang.translate("覆盖"),
                            false
                        ) {
                            runInstall(insp, scope, context, showDialog, onToast) { reloadTick++ }
                        }
                    )
                } else {
                    runInstall(insp, scope, context, showDialog, onToast) { reloadTick++ }
                }
            }
        }
    }

    PageHeader(
        Lang.translate("插件"),
        Lang.translate("便携插件可在电脑版和安卓版运行，只使用声明过的权限。")
    )
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TclText("便携插件包",
                    13f,
                    TclColors.Text,
                    androidx.compose.ui.text.font.FontWeight.Bold
                )
                Spacer(Modifier.height(3.dp))
                TclText(
                    Lang.translate("插件包大小") + " ≤ 2MB · " + Lang.translate("权限"),
                    11f,
                    TclColors.TextTertiary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TclButton("文档", TclButtonType.Normal) {
                    top.tcraft.launcher.MiscService.openUrl(context, docsUrl())
                }
                TclButton("导入插件", TclButtonType.Theme) {
                    picker.launch(arrayOf("application/zip", "application/octet-stream"))
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    val plugins = PortablePlugins.plugins
    if (plugins.isEmpty()) {
        GlassCard { EmptyHint(Lang.translate("还没有安装任何插件。")) }
    } else {
        plugins.forEach { plugin ->
            PluginCard(
                plugin = plugin,
                expanded = expandedId == plugin.id,
                onToggleExpand = {
                    expandedId = if (expandedId == plugin.id) null else plugin.id
                },
                onToggleEnabled = {
                    PortablePlugins.setEnabled(plugin.id, !PortablePlugins.isEnabled(plugin.id))
                    reloadTick++
                },
                onDelete = {
                    showDialog(
                        TclDialog.Confirm(
                            Lang.translate("删除插件"),
                            plugin.displayName,
                            Lang.translate("删除"),
                            true
                        ) {
                            PortablePlugins.delete(context, plugin.id)
                            onToast(Lang.translate("删除插件"), plugin.displayName)
                            reloadTick++
                        }
                    )
                },
                onOpenPage = { pageId -> onSection("plugin:${plugin.id}:$pageId") },
                onRunCommand = { cmd ->
                    runPluginCommand(context, plugin, cmd, scope, onToast)
                }
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun docsUrl(): String {
    val base = top.tcraft.launcher.LauncherPrefs.DOCS_URL
    return base + when (Lang.activeMode()) {
        1 -> "en/"
        2 -> "zh-tw/"
        else -> ""
    }
}

@Composable
private fun PluginCard(
    plugin: PortablePlugin,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleEnabled: () -> Unit,
    onDelete: () -> Unit,
    onOpenPage: (String) -> Unit,
    onRunCommand: (PortableCommand) -> Unit
) {
    val context = LocalContext.current
    val enabled = PortablePlugins.isEnabled(plugin.id) && plugin.loadError.isBlank()
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PluginIcon(plugin, context)
            Column(Modifier.weight(1f)) {
                TclText(
                    plugin.displayName,
                    13.5f,
                    TclColors.Text,
                    androidx.compose.ui.text.font.FontWeight.SemiBold,
                    maxLines = 1
                )
                TclText("v${plugin.version} · ${plugin.author}", 11f, TclColors.TextSecondary, maxLines = 1)
            }
            Tag(
                if (plugin.desktopOnly) Lang.translate("仅桌面") else Lang.translate("便携"),
                if (plugin.desktopOnly) TclColors.TextTertiary else TclColors.Accent
            )
            Spacer(Modifier.width(6.dp))
            Tag(
                if (enabled) Lang.translate("已启用") else Lang.translate("已禁用"),
                if (enabled) TclColors.Green else TclColors.TextTertiary
            )
        }
        if (plugin.loadError.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            TclText(
                Lang.translate("插件无法加载") + "：" + plugin.loadError,
                11.5f, TclColors.RedDark, lineHeight = 17f
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (!plugin.desktopOnly && plugin.loadError.isBlank()) {
                TclButton(
                    if (enabled) Lang.translate("禁用") else Lang.translate("启用"),
                    TclButtonType.Normal,
                    Modifier.height(28.dp),
                    onClick = onToggleEnabled
                )
            }
            TclButton("详情", TclButtonType.Normal, Modifier.height(28.dp), onClick = onToggleExpand)
            if (!plugin.desktopOnly) {
                TclButton("删除", TclButtonType.Red, Modifier.height(28.dp), onClick = onDelete)
            }
        }
        TclExpand(visible = expanded) {
            Spacer(Modifier.height(10.dp))
            DividerLine()
            Spacer(Modifier.height(8.dp))
            KVRow(Lang.translate("标识"), plugin.id, 72.dp)
            KVRow(Lang.translate("版本"), plugin.version, 72.dp)
            KVRow(Lang.translate("作者"), plugin.author, 72.dp)
            KVRow(
                Lang.translate("插件格式"),
                if (plugin.desktopOnly) Lang.translate("仅桌面") else Lang.translate("便携"),
                72.dp
            )
            Spacer(Modifier.height(8.dp))
            TclText("权限", 12f, TclColors.TextSecondary)
            Spacer(Modifier.height(4.dp))
            if (plugin.permissions.isEmpty()) {
                TclText("未声明权限", 11f, TclColors.TextTertiary)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    plugin.permissions.forEach { Tag(it, TclColors.Accent) }
                }
            }
            Spacer(Modifier.height(8.dp))
            TclText("页面", 12f, TclColors.TextSecondary)
            Spacer(Modifier.height(4.dp))
            plugin.pages.forEach { page ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    TclText(page.title, 12.5f, TclColors.Text, modifier = Modifier.weight(1f), maxLines = 1)
                    TclText("查看插件页面",
                        11.5f,
                        TclColors.Accent,
                        modifier = Modifier.clickNoRipple { onOpenPage(page.id) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            TclText("命令", 12f, TclColors.TextSecondary)
            Spacer(Modifier.height(4.dp))
            if (plugin.commands.isEmpty()) {
                TclText("没有命令", 11f, TclColors.TextTertiary)
            } else {
                plugin.commands.forEach { cmd ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            TclText(cmd.name, 12f, TclColors.Text, androidx.compose.ui.text.font.FontWeight.SemiBold)
                            if (cmd.description.isNotBlank()) {
                                TclText(cmd.description, 11f, TclColors.TextSecondary, maxLines = 1)
                            }
                        }
                        TclButton("运行", TclButtonType.Normal, Modifier.height(28.dp)) {
                            onRunCommand(cmd)
                        }
                    }
                }
            }
        }
    }
}

private fun runInstall(
    inspection: Inspection,
    scope: CoroutineScope,
    context: Context,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    after: () -> Unit
) {
    scope.launch {
        runCatching { PortablePlugins.install(context, inspection) }
            .onSuccess { onToast(Lang.translate("插件已导入"), inspection.preview.displayName) }
            .onFailure { showPluginFailure(showDialog, it) }
        after()
    }
}

internal fun runPluginCommand(
    context: Context,
    plugin: PortablePlugin,
    cmd: PortableCommand,
    scope: CoroutineScope,
    onToast: (String, String) -> Unit
) {
    val store = PortablePlugins.store(context, plugin.id)
    val runner = PluginActionRunner(context, plugin, store, emptyMap(), onToast, {}, {})
    val ctx = TemplateCtx(null, "", store.snapshot(), emptyMap(), plugin)
    scope.launch {
        runCatching { runner.execute(cmd.action, ctx) }
            .onFailure { onToast(Lang.translate("插件运行失败"), (it as? PluginException)?.let { e -> Lang.translate(e.reason) + e.detail } ?: (it.message ?: "")) }
    }
}

private fun showPluginFailure(showDialog: (TclDialog) -> Unit, error: Throwable) {
    val ex = error as? PluginException
    val message = if (ex != null) Lang.translate(ex.reason) + ex.detail else (error.message ?: "")
    showDialog(TclDialog.Info(Lang.translate("插件导入失败"), message))
}

@Composable
fun PluginRenderPage(
    pluginId: String,
    pageId: String,
    onSection: (String) -> Unit,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val plugin = PortablePlugins.plugins.firstOrNull { it.id == pluginId }
    if (plugin == null) {
        GlassCard { EmptyHint(Lang.translate("插件格式")) }
        return
    }
    if (!PortablePlugins.isEnabled(plugin.id)) {
        GlassCard { EmptyHint(Lang.translate("插件未启用")) }
        return
    }
    val pageMeta = plugin.pages.firstOrNull { it.id == pageId }
    if (pageMeta == null) {
        GlassCard { EmptyHint(Lang.translate("页面文件缺失")) }
        return
    }
    // Page JSON is read and parsed on IO so opening a plugin page never
    // blocks a frame; the first value is the loaded flag to tell apart the
    // loading state from an invalid page.
    val pageState by produceState<Pair<Boolean, top.tcraft.launcher.PortablePage?>>(
        false to null, pluginId, pageId
    ) {
        value = true to withContext(Dispatchers.IO) {
            PortablePlugins.loadPage(context, plugin, pageMeta)
        }
    }
    if (!pageState.first) {
        GlassCard { EmptyHint(Lang.translate("正在加载插件页面…")) }
        return
    }
    val page = pageState.second
    if (page == null) {
        GlassCard { TclText("页面格式无效", 12f, TclColors.RedDark) }
        return
    }

    val store = remember(pluginId) { PortablePlugins.store(context, pluginId) }
    val inputs = remember { mutableStateMapOf<String, String>() }
    var sourceBody by remember { mutableStateOf<String?>(null) }
    var sourceJson by remember { mutableStateOf<Any?>(null) }
    var sourceFailed by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableIntStateOf(0) }

    DisposableEffect(pluginId, pageId) {
        val key = "$pluginId:$pageId"
        PortablePlugins.registerPageRefresh(key) { reloadTick++ }
        onDispose { PortablePlugins.unregisterPageRefresh(key) }
    }

    LaunchedEffect(page.sourceUrl, reloadTick) {
        val url = page.sourceUrl ?: return@LaunchedEffect
        withContext(Dispatchers.IO) { runCatching { PluginHttp.fetch(url) } }
            .onSuccess { body ->
                sourceBody = body
                sourceJson = parseSourceJson(body)
                sourceFailed = false
            }
            .onFailure { sourceFailed = true }
        val interval = page.refresh.takeIf { it >= PluginLimits.MIN_REFRESH_SECONDS } ?: return@LaunchedEffect
        while (true) {
            delay(interval * 1000L)
            withContext(Dispatchers.IO) { runCatching { PluginHttp.fetch(url) } }
                .onSuccess { body ->
                    sourceBody = body
                    sourceJson = parseSourceJson(body)
                    sourceFailed = false
                }
                .onFailure { sourceFailed = true }
        }
    }

    val ctx = remember(sourceJson, sourceBody, store.snapshot(), inputs.toMap(), plugin) {
        TemplateCtx(sourceJson, sourceBody ?: "", store.snapshot(), inputs.toMap(), plugin)
    }
    val runner = remember(plugin, store, inputs.toMap()) {
        PluginActionRunner(
            context,
            plugin,
            store,
            inputs.toMap(),
            onToast,
            { target -> onSection("plugin:${plugin.id}:$target") },
            { reloadTick++ }
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 28.dp)
    ) {
        PageHeader(page.title, page.subtitle)
        if (sourceFailed) {
            TclText("网络请求失败", 11.5f, TclColors.RedDark)
            Spacer(Modifier.height(8.dp))
        }
        page.widgets.forEach { widget ->
            RenderWidget(
                widget = widget,
                plugin = plugin,
                store = store,
                inputs = inputs,
                sourceJson = sourceJson,
                sourceBody = sourceBody ?: "",
                ctx = ctx,
                runner = runner,
                scope = scope,
                context = context,
                onToast = onToast
            )
        }
    }
}

@Composable
private fun RenderWidget(
    widget: JSONObject,
    plugin: PortablePlugin,
    store: PluginStore,
    inputs: androidx.compose.runtime.snapshots.SnapshotStateMap<String, String>,
    sourceJson: Any?,
    sourceBody: String,
    ctx: TemplateCtx,
    runner: PluginActionRunner,
    scope: CoroutineScope,
    context: Context,
    onToast: (String, String) -> Unit
) {
    when (widget.optString("type")) {
        "heading" -> {
            Column {
                Text(
                    ctx.render(PortablePlugins.localize(widget.opt("text"))),
                    style = tclText(15f, TclColors.Text, androidx.compose.ui.text.font.FontWeight.SemiBold)
                )
                val subtitle = ctx.render(PortablePlugins.localize(widget.opt("subtitle")))
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = tclText(11.5f, TclColors.TextSecondary))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        "text" -> {
            val size = widget.optInt("size", 13).coerceIn(11, 24)
            Text(
                ctx.render(PortablePlugins.localize(widget.opt("text"))),
                style = tclText(size.toFloat(), toneColor(widget.optString("tone")))
            )
            Spacer(Modifier.height(8.dp))
        }
        "card" -> {
            GlassCard {
                val title = ctx.render(PortablePlugins.localize(widget.opt("title")))
                if (title.isNotBlank()) {
                    Text(title, style = tclText(12.5f, TclColors.Text, androidx.compose.ui.text.font.FontWeight.SemiBold))
                    Spacer(Modifier.height(6.dp))
                }
                val nested = widget.optJSONArray("widgets") ?: JSONArray()
                for (i in 0 until nested.length()) {
                    nested.optJSONObject(i)?.let { child ->
                        RenderWidget(child, plugin, store, inputs, sourceJson, sourceBody, ctx, runner, scope, context, onToast)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        "stats" -> {
            val items = widget.optJSONArray("items") ?: JSONArray()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    Column {
                        Text(ctx.render(PortablePlugins.localize(item.opt("label"))), style = tclText(11f, TclColors.Accent))
                        Spacer(Modifier.height(3.dp))
                        Text(
                            ctx.render(PortablePlugins.localize(item.opt("value"))),
                            style = tclText(17f, TclColors.Text, androidx.compose.ui.text.font.FontWeight.Bold)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        "list" -> {
            val items = resolveList(sourceJson, widget.optString("source"))
            if (items.isEmpty()) {
                Text(
                    ctx.render(PortablePlugins.localize(widget.opt("empty"))),
                    style = tclText(11.5f, TclColors.TextTertiary)
                )
            } else {
                val itemTemplate = widget.optJSONObject("item") ?: JSONObject()
                items.take(PluginLimits.MAX_LIST_ITEMS).forEach { element ->
                    val itemCtx = TemplateCtx(element, sourceBody, store.snapshot(), inputs.toMap(), plugin)
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                itemCtx.render(PortablePlugins.localize(itemTemplate.opt("title"))),
                                style = tclText(12.5f, TclColors.Text, androidx.compose.ui.text.font.FontWeight.SemiBold)
                            )
                            val subtitle = itemCtx.render(PortablePlugins.localize(itemTemplate.opt("subtitle")))
                            if (subtitle.isNotBlank()) {
                                Text(subtitle, style = tclText(11f, TclColors.TextSecondary))
                            }
                        }
                        val badge = itemCtx.render(PortablePlugins.localize(itemTemplate.opt("badge")))
                        if (badge.isNotBlank()) Tag(badge, TclColors.TextTertiary)
                    }
                    DividerLine()
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        "buttons" -> {
            val items = widget.optJSONArray("items") ?: JSONArray()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val action = item.optJSONObject("action") ?: continue
                    val type = when (item.optString("style")) {
                        "primary" -> TclButtonType.Theme
                        "danger" -> TclButtonType.Red
                        else -> TclButtonType.Normal
                    }
                    TclButton(ctx.render(PortablePlugins.localize(item.opt("label"))), type) {
                        scope.launch {
                            runCatching { runner.execute(action, ctx) }
                                .onFailure { onToastFailure(onToast, it) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        "image" -> {
            val src = ctx.render(widget.optString("src"))
            val height = widget.optInt("height", 120).coerceIn(40, 240)
            PluginImage(File(PortablePlugins.pluginRoot(context, plugin.id), src), height)
            Spacer(Modifier.height(8.dp))
        }
        "input" -> {
            val inputId = widget.optString("id")
            if (!inputs.containsKey(inputId)) {
                inputs[inputId] = ctx.render(PortablePlugins.localize(widget.opt("initial")))
            }
            TclInputField(
                inputs[inputId].orEmpty(),
                ctx.render(PortablePlugins.localize(widget.opt("hint"))),
                Modifier.fillMaxWidth()
            ) { inputs[inputId] = it }
            val submit = widget.optJSONObject("submit")
            if (submit != null) {
                Spacer(Modifier.height(6.dp))
                TclButton("提交", TclButtonType.Theme, Modifier.height(30.dp)) {
                    scope.launch {
                        runCatching { runner.execute(submit, ctx) }
                            .onFailure { onToastFailure(onToast, it) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        "divider" -> {
            DividerLine()
            Spacer(Modifier.height(8.dp))
        }
        "space" -> {
            val height = widget.optInt("height", 12).coerceIn(4, 40)
            Spacer(Modifier.height(height.dp))
        }
        else -> Unit
    }
}

private fun resolveList(sourceJson: Any?, path: String): List<Any?> {
    if (path.isBlank()) return emptyList()
    val clean = path.removePrefix("source.")
    var current: Any? = sourceJson
    for (part in clean.split('.')) {
        current = when (current) {
            is JSONObject -> current.opt(part)
            is JSONArray -> current.opt(part.toIntOrNull() ?: -1)
            else -> return emptyList()
        } ?: return emptyList()
    }
    val array = current as? JSONArray ?: return emptyList()
    return (0 until array.length()).map { array.opt(it) }
}

private fun parseSourceJson(body: String): Any? {
    val trimmed = body.trim()
    if (trimmed.isEmpty()) return null
    return runCatching {
        if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
    }.getOrNull()
}

private fun toneColor(tone: String): Color = when (tone) {
    "muted" -> TclColors.TextSecondary
    "accent" -> TclColors.Accent
    "danger" -> TclColors.RedDark
    else -> TclColors.Text
}

private fun onToastFailure(onToast: (String, String) -> Unit, error: Throwable) {
    val ex = error as? PluginException
    val message = if (ex != null) Lang.translate(ex.reason) + ex.detail else (error.message ?: "")
    onToast(Lang.translate("插件导入失败"), message)
}

internal class PluginActionRunner(
    private val context: Context,
    private val plugin: PortablePlugin,
    private val store: PluginStore,
    private val inputs: Map<String, String>,
    private val onToast: (String, String) -> Unit,
    private val onGoto: (String) -> Unit,
    private val onRefresh: () -> Unit
) {
    suspend fun execute(action: JSONObject, ctx: TemplateCtx) {
        val type = action.optString("type")
        val required = PluginLimits.ACTION_PERMISSION[type]
            ?: throw PluginException("不允许的动作：", type)
        if (required !in plugin.permissions) throw PluginException("未声明权限：", required)
        if (type == "http" && action.has("store") && "storage" !in plugin.permissions) {
            throw PluginException("未声明权限：", "storage")
        }
        when (type) {
            "toast" -> {
                val title = ctx.render(action.optString("title")).ifBlank { plugin.displayName }
                onToast(title, ctx.render(action.optString("text")))
            }
            "copy" -> {
                val text = ctx.render(action.optString("text"))
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("TCraft", text))
                onToast(Lang.translate("复制"), text)
            }
            "open" -> {
                val url = ctx.render(action.optString("url"))
                if (!PluginHttp.isPublicUrl(url)) throw PluginException("不允许的地址")
                if (!top.tcraft.launcher.MiscService.openUrl(context, url)) {
                    onToast(Lang.translate("打开"), url)
                }
            }
            "goto" -> onGoto(ctx.render(action.optString("page")))
            "refresh" -> {
                val target = ctx.render(action.optString("page"))
                if (target.isBlank()) onRefresh() else PortablePlugins.refreshPage(plugin.id, target)
            }
            "store.set" -> {
                store.set(ctx.render(action.optString("key")), ctx.render(action.optString("value")))
                onRefresh()
            }
            "store.clear" -> {
                store.clear(ctx.render(action.optString("key")).ifBlank { null })
                onRefresh()
            }
            "http" -> {
                val method = action.optString("method", "GET").uppercase().ifBlank { "GET" }
                val url = ctx.render(action.optString("url"))
                val body = action.optString("body")?.let { ctx.render(it) }
                val response = PluginHttp.request(method, url, body)
                val storeKey = action.optString("store")
                if (storeKey.isNotBlank()) {
                    store.set(storeKey, response)
                }
                val refreshTarget = ctx.render(action.optString("page"))
                if (action.optBoolean("refresh", false)) {
                    if (refreshTarget.isBlank()) onRefresh() else PortablePlugins.refreshPage(plugin.id, refreshTarget)
                }
            }
            else -> throw PluginException("不允许的动作：", action.optString("type"))
        }
    }
}

@Composable
private fun PluginIcon(plugin: PortablePlugin, context: Context) {
    val bitmap = produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, plugin.id, plugin.icon) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val file = PortablePlugins.resolveIconFile(context, plugin) ?: return@runCatching null
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(
        Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(TclColors.Line.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
    ) {
        val b = bitmap.value
        if (b != null) {
            Image(b, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(
                painterResource(TclIcons.puzzle),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = TclColors.TextSecondary
            )
        }
    }
    Spacer(Modifier.width(8.dp))
}

@Composable
private fun PluginImage(file: File, height: Int) {
    val bitmap = produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file.absolutePath) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(TclColors.Line.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
    ) {
        bitmap.value?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}
