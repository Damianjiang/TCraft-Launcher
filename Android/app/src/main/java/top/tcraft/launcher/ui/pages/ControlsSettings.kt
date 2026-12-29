package top.tcraft.launcher.ui.pages

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.ControlConverter
import top.tcraft.launcher.ControlLayoutEditorActivity
import top.tcraft.launcher.ControlLayoutStore
import top.tcraft.launcher.ControlScheme
import top.tcraft.launcher.ControlSchemeStore
import top.tcraft.launcher.GameControlItem
import top.tcraft.launcher.InstanceConfig
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LayoutMetaScanner
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.SettingRow
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclDropdown
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors

@Composable
internal fun ControlsSettings(showDialog: (TclDialog) -> Unit, onToast: (String, String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val instances = InstanceStore.instances
    var selectedName by remember { mutableStateOf("") }
    var schemes by remember { mutableStateOf<List<ControlScheme>>(emptyList()) }
    var schemeId by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<GameControlItem>>(emptyList()) }
    var loaded by remember(selectedName) { mutableStateOf(false) }
    var tick by remember(selectedName) { mutableStateOf(0) }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
            }
            if (text.isNullOrBlank()) {
                onToast(Lang.translate("导入失败"), Lang.translate("无法读取文件"))
                return@launch
            }
            val imported = withContext(Dispatchers.IO) {
                ControlSchemeStore.importJson(context, text)
                    ?: ControlConverter.fromExternal(text, "导入布局")?.also { ControlSchemeStore.save(context, it) }
            }
            if (imported == null) onToast(Lang.translate("导入失败"), Lang.translate("布局文件格式不正确"))
            else {
                schemes = withContext(Dispatchers.IO) { ControlSchemeStore.list(context) }
                schemeId = imported.id
                items = imported.items.toMutableList()
                        tick++
                onToast(Lang.translate("已导入布局"), imported.name)
            }
        }
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val json = withContext(Dispatchers.IO) {
                val scheme = ControlSchemeStore.list(context).firstOrNull { it.id == schemeId }
                if (scheme == null) null else ControlConverter.toExternal(scheme)
            }
            if (json == null) {
                onToast(Lang.translate("导出失败"), Lang.translate("布局不存在"))
                return@launch
            }
            withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) } }
            }
            onToast(Lang.translate("已导出布局"), schemes.firstOrNull { it.id == schemeId }?.name.orEmpty())
        }
    }

    val editorLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        schemes = ControlSchemeStore.list(context)
        items = ControlSchemeStore.load(context, schemeId)?.items?.toMutableList()
            ?: ControlLayoutStore.defaults()
        tick++
    }

    fun openEditor() {
        if (schemeId.isBlank()) return
        editorLauncher.launch(
            Intent(context, ControlLayoutEditorActivity::class.java)
                .putExtra(ControlLayoutEditorActivity.EXTRA_SCHEME_ID, schemeId)
        )
    }

    fun bindScope(scopeName: String, id: String) {
        if (scopeName.isEmpty()) ControlSchemeStore.setGlobalId(context, id)
        else InstanceConfig.setControlScheme(scopeName, id)
    }

    LaunchedEffect(selectedName) {
        loaded = false
        val result = withContext(Dispatchers.IO) {
            var all = ControlSchemeStore.list(context)
            val id = if (selectedName.isEmpty()) {
                ControlSchemeStore.globalId(context)
            } else {
                val bound = InstanceConfig.controlScheme(selectedName)
                when {
                    bound == ControlSchemeStore.FOLLOW_GLOBAL -> ControlSchemeStore.globalId(context)
                    bound.isNotBlank() && all.any { it.id == bound } -> bound
                    else -> {
                        ControlSchemeStore.migrateLegacy(context, selectedName)?.let {
                            all = ControlSchemeStore.list(context)
                            it.id
                        } ?: ControlSchemeStore.globalId(context)
                    }
                }
            }
            Pair(all, id)
        }
        schemes = result.first
        schemeId = result.second
        items = ControlSchemeStore.load(context, schemeId)?.items?.toMutableList()
            ?: ControlLayoutStore.defaults()
        loaded = true
        tick++
    }

    fun refreshSchemes() {
        schemes = ControlSchemeStore.list(context)
    }

    val activeScheme = schemes.firstOrNull { it.id == schemeId }

    fun persist() {
        if (schemeId.isBlank()) return
        val base = activeScheme ?: ControlSchemeStore.load(context, schemeId) ?: return
        val updated = base.copy(items = items.toMutableList())
        ControlSchemeStore.save(context, updated)
    }

    fun save() = persist()

    fun newScheme() {
        showDialog(
            TclDialog.Input(Lang.translate("新建布局"), Lang.translate("输入布局名称"), Lang.translate("新布局")) { name ->
                val clean = name.trim().ifBlank { Lang.translate("新布局") }
                val scheme = ControlScheme(name = clean, items = items.toMutableList())
                ControlSchemeStore.save(context, scheme)
                bindScope(selectedName, scheme.id)
                refreshSchemes()
                schemeId = scheme.id
                tick++
                onToast(Lang.translate("已新建布局"), clean)
            }
        )
    }

    fun renameScheme() {
        val current = activeScheme ?: return
        showDialog(
            TclDialog.Input(Lang.translate("重命名布局"), Lang.translate("输入新名称"), current.name) { name ->
                val clean = name.trim().ifBlank { current.name }
                current.name = clean
                ControlSchemeStore.save(context, current)
                refreshSchemes()
                tick++
                onToast(Lang.translate("已重命名"), clean)
            }
        )
    }

    fun duplicateScheme() {
        val copy = ControlSchemeStore.duplicate(context, schemeId) ?: return
        bindScope(selectedName, copy.id)
        refreshSchemes()
        schemeId = copy.id
        tick++
        onToast(Lang.translate("已复制布局"), copy.name)
    }

    fun deleteScheme() {
        val current = activeScheme ?: return
        if (schemes.size <= 1) {
            onToast(Lang.translate("无法删除"), Lang.translate("至少保留一套布局"))
            return
        }
        showDialog(
            TclDialog.Confirm(Lang.translate("删除布局"), Lang.translate("确定删除「#」吗？").replace("#", current.name), confirmText = "删除", danger = true) {
                ControlSchemeStore.delete(context, current.id)
                val next = ControlSchemeStore.list(context).firstOrNull()
                if (next != null) {
                    bindScope(selectedName, next.id)
                    schemeId = next.id
                    items = next.items.toMutableList()
                }
                refreshSchemes()
                        tick++
                onToast(Lang.translate("已删除布局"), current.name)
            }
        )
    }

    PageHeader(
        Lang.translate("控制"),
        Lang.translate("管理多套具名布局并绑定到当前实例；编辑后可即时保存，下次启动游戏生效。")
    )

    if (!loaded) {
        GlassCard { TclText("正在加载布局…", 12f, TclColors.TextSecondary) }
        return
    }

    GlassCard(title = Lang.translate("编辑对象")) {
        val names = listOf(Lang.translate("全局布局（默认）")) + instances.map { it.name }
        val index = if (selectedName.isEmpty()) 0 else (names.indexOf(selectedName).coerceAtLeast(0))
        TclDropdown(names, index, width = 180.dp) { i ->
            selectedName = if (i == 0) "" else names[i]
        }
    }
    Spacer(Modifier.height(16.dp))

    // The scanner reads every scheme JSON on disk; keep it off the main
    // thread so opening the control page never blocks a frame.
    val metas by produceState(emptyList<top.tcraft.launcher.LayoutMeta>(), schemes, tick) {
        value = withContext(Dispatchers.IO) { LayoutMetaScanner.scan(context) }
    }
    if (metas.isNotEmpty()) {
        GlassCard(title = Lang.translate("布局元数据")) {
            metas.forEach { meta ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    TclText(meta.name, 12f, TclColors.Text, modifier = Modifier.weight(1f))
                    TclText("v${meta.version} · ${meta.buttons} " + Lang.translate("控件") + " · ${meta.updated}", 10.5f, TclColors.TextTertiary)
                }
                Spacer(Modifier.height(3.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    GlassCard(title = Lang.translate("布局方案")) {
        SettingRow(
            Lang.translate("当前方案"),
            if (selectedName.isEmpty()) Lang.translate("全局默认布局，所有未单独设置的实例都使用它")
            else Lang.translate("该实例启动游戏时使用的布局")
        ) {
            val labels = schemes.map { it.name + "（${it.items.count { item -> item.visible }} 控件）" }
            val options = if (selectedName.isEmpty()) labels else listOf(Lang.translate("跟随全局")) + labels
            val currentIdx = if (selectedName.isNotEmpty() && InstanceConfig.controlScheme(selectedName) == ControlSchemeStore.FOLLOW_GLOBAL) 0
                else (schemes.indexOfFirst { it.id == schemeId }.coerceAtLeast(0)) + (if (selectedName.isEmpty()) 0 else 1)
            TclDropdown(options, currentIdx.coerceIn(0, options.lastIndex.coerceAtLeast(0)), width = 180.dp) { i ->
                if (selectedName.isNotEmpty() && i == 0) {
                    InstanceConfig.setControlScheme(selectedName, ControlSchemeStore.FOLLOW_GLOBAL)
                    schemeId = ControlSchemeStore.globalId(context)
                } else {
                    val scheme = schemes[if (selectedName.isEmpty()) i else i - 1]
                    schemeId = scheme.id
                    bindScope(selectedName, scheme.id)
                }
                items = ControlSchemeStore.load(context, schemeId)?.items?.toMutableList()
                    ?: ControlLayoutStore.defaults()
                        tick++
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton("新建", TclButtonType.Normal, Modifier.height(28.dp)) { newScheme() }
            TclButton("重命名", TclButtonType.Normal, Modifier.height(28.dp)) { renameScheme() }
            TclButton("复制", TclButtonType.Normal, Modifier.height(28.dp)) { duplicateScheme() }
            TclButton("删除", TclButtonType.Red, Modifier.height(28.dp)) { deleteScheme() }
        }
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton("导入", TclButtonType.Normal, Modifier.height(28.dp)) {
                importPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
            TclButton("导出", TclButtonType.Normal, Modifier.height(28.dp)) {
                exportPicker.launch("tcl-layout-${activeScheme?.name ?: "scheme"}.json")
            }
        }
    }
    Spacer(Modifier.height(16.dp))

    GlassCard(title = Lang.translate("布局编辑")) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(TclColors.fieldBg)
                .border(1.dp, TclColors.AccentPale, RoundedCornerShape(8.dp))
        ) {
            ControlPreview(items = items, tick = tick, onOpen = { openEditor() })
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TclButton("全屏编辑布局", TclButtonType.Theme, Modifier.height(30.dp)) { openEditor() }
            TclButton("恢复默认", TclButtonType.Normal, Modifier.height(30.dp)) {
                items = ControlLayoutStore.defaults().toMutableList()
                save()
                tick++
                onToast(Lang.translate("已恢复默认布局"), selectedName)
            }
        }
    }


}

private fun radiusOf(item: GameControlItem, w: Float, h: Float): Float =
    (minOf(w, h) * 0.11f) * item.size.coerceIn(0.6f, 1.8f)

@Composable
private fun ControlPreview(
    items: List<GameControlItem>,
    tick: Int,
    onOpen: () -> Unit
) {
    val accent = TclColors.Accent
    val fill = TclColors.fieldBg
    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { onOpen() } }
    ) {
        @Suppress("UNUSED_VARIABLE")
        val revision = tick
        drawItems(items, accent, fill)
    }
}

private fun DrawScope.drawItems(
    items: List<GameControlItem>,
    accent: Color,
    fillColor: Color
) {
    val w = size.width
    val h = size.height
    val native = drawContext.canvas.nativeCanvas
    val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(28, 214, 190, 134)
        strokeWidth = 1f
        style = Paint.Style.STROKE
    }
    val step = minOf(w, h) / 8f
    var gx = step
    while (gx < w) {
        native.drawLine(gx, 0f, gx, h, gridPaint)
        gx += step
    }
    var gy = step
    while (gy < h) {
        native.drawLine(0f, gy, w, gy, gridPaint)
        gy += step
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(255, 248, 230)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    for (item in items) {
        if (!item.visible) continue
        val cx = item.x * w
        val cy = item.y * h
        val r = radiusOf(item, w, h)
        val body = fillColor.copy(alpha = 0.5f * item.opacity)
        val strokeColor = accent.copy(alpha = 0.65f)
        if (item.joystick) {
            drawCircle(color = body, radius = r * 1.18f, center = Offset(cx, cy))
            drawCircle(color = strokeColor, radius = r * 1.18f, center = Offset(cx, cy), style = Stroke(2.5f))
            drawCircle(color = strokeColor.copy(alpha = 0.55f), radius = r * 0.44f, center = Offset(cx, cy), style = Stroke(2f))
        } else {
            val box = androidx.compose.ui.geometry.Size(r * 2f, r * 2f)
            val corner = androidx.compose.ui.geometry.CornerRadius(r * 0.32f, r * 0.32f)
            when (item.style) {
                1 -> drawCircle(color = body, radius = r, center = Offset(cx, cy))
                2 -> drawRect(color = body, topLeft = Offset(cx - r, cy - r), size = box)
                else -> drawRoundRect(color = body, topLeft = Offset(cx - r, cy - r), size = box, cornerRadius = corner)
            }
            when (item.style) {
                1 -> drawCircle(color = strokeColor, radius = r, center = Offset(cx, cy), style = Stroke(2.5f))
                2 -> drawRect(color = strokeColor, topLeft = Offset(cx - r, cy - r), size = box, style = Stroke(2.5f))
                else -> drawRoundRect(
                    color = strokeColor,
                    topLeft = Offset(cx - r, cy - r),
                    size = box,
                    cornerRadius = corner,
                    style = Stroke(2.5f)
                )
            }
        }
        val label = Lang.translate(item.label)
        textPaint.textSize = if (label.length > 2) r * 0.34f else r * 0.52f
        val fm = textPaint.fontMetrics
        native.drawText(label, cx, cy - (fm.descent + fm.ascent) / 2f, textPaint)
    }
}
