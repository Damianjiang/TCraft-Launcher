package top.tcraft.launcher.ui.pages

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import android.net.Uri
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.ControlLayoutStore
import top.tcraft.launcher.ControlScheme
import top.tcraft.launcher.ControlSchemeStore
import top.tcraft.launcher.ControlOption
import top.tcraft.launcher.GameControlCatalog
import top.tcraft.launcher.GameControlItem
import top.tcraft.launcher.InstanceConfig
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.Lang
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.SettingRow
import top.tcraft.launcher.ui.components.SliderRow
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclDropdown
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.roundToInt

// In-game touch-control layout editor with named, reusable schemes (FCL-style).
// A global default scheme is always editable, even with no instances. Every instance
// either follows the global scheme or binds a dedicated one.
@Composable
internal fun ControlsSettings(showDialog: (TclDialog) -> Unit, onToast: (String, String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val instances = InstanceStore.instances
    // GLOBAL is the sentinel scope for the shared default layout.
    var selectedName by remember { mutableStateOf("") }
    var schemes by remember { mutableStateOf<List<ControlScheme>>(emptyList()) }
    var schemeId by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<GameControlItem>>(emptyList()) }
    var loaded by remember(selectedName) { mutableStateOf(false) }
    var tick by remember(selectedName) { mutableStateOf(0) }
    var selectedId by remember(selectedName) { mutableStateOf<String?>(null) }
    var dragging by remember { mutableStateOf<GameControlItem?>(null) }
    var canvasW by remember { mutableFloatStateOf(0f) }
    var canvasH by remember { mutableFloatStateOf(0f) }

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
            val imported = withContext(Dispatchers.IO) { ControlSchemeStore.importJson(context, text) }
            if (imported == null) onToast(Lang.translate("导入失败"), Lang.translate("布局文件格式不正确"))
            else {
                schemes = withContext(Dispatchers.IO) { ControlSchemeStore.list(context) }
                schemeId = imported.id
                items = imported.items.toMutableList()
                selectedId = null
                tick++
                onToast(Lang.translate("已导入布局"), imported.name)
            }
        }
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val json = withContext(Dispatchers.IO) { ControlSchemeStore.exportJson(context, schemeId) }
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
        selectedId = null
        loaded = true
        tick++
    }

    fun refreshSchemes() {
        schemes = ControlSchemeStore.list(context)
    }

    val allOptions = remember { GameControlCatalog.groups().flatMap { g -> g.options } }

    fun persist() {
        if (schemeId.isBlank()) return
        ControlSchemeStore.load(context, schemeId)?.let {
            it.items = items.toMutableList()
            ControlSchemeStore.save(context, it)
        }
    }

    fun save() = persist()
    val selected = items.firstOrNull { it.id == selectedId }
    val activeScheme = schemes.firstOrNull { it.id == schemeId }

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
            TclDialog.Confirm(Lang.translate("删除布局"), Lang.translate("确定删除「#」吗？").replace("#", current.name), "删除", true) {
                ControlSchemeStore.delete(context, current.id)
                val next = ControlSchemeStore.list(context).firstOrNull()
                if (next != null) {
                    bindScope(selectedName, next.id)
                    schemeId = next.id
                    items = next.items.toMutableList()
                }
                refreshSchemes()
                selectedId = null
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
        GlassCard { TclText(Lang.translate("正在加载布局…"), 12f, TclColors.TextSecondary) }
        return
    }

    GlassCard(title = Lang.translate("编辑对象")) {
        TclText(
            Lang.translate("「全局布局」是所有实例的默认布局；实例可单独选择其它布局，未选择时自动跟随全局。"),
            11.5f, TclColors.TextTertiary, lineHeight = 16f
        )
        Spacer(Modifier.height(8.dp))
        val names = listOf(Lang.translate("全局布局（默认）")) + instances.map { it.name }
        val index = if (selectedName.isEmpty()) 0 else (names.indexOf(selectedName).coerceAtLeast(0))
        TclDropdown(names, index, width = 180.dp) { i ->
            selectedName = if (i == 0) "" else names[i]
        }
    }
    Spacer(Modifier.height(12.dp))

    GlassCard(title = Lang.translate("布局方案")) {
        TclText(
            Lang.translate("可为每个实例选择一套布局，支持新建、重命名、复制、删除与导入导出。"),
            11.5f, TclColors.TextTertiary
        )
        Spacer(Modifier.height(8.dp))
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
                selectedId = null
                tick++
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton(Lang.translate("新建"), TclButtonType.Normal, Modifier.height(28.dp)) { newScheme() }
            TclButton(Lang.translate("重命名"), TclButtonType.Normal, Modifier.height(28.dp)) { renameScheme() }
            TclButton(Lang.translate("复制"), TclButtonType.Normal, Modifier.height(28.dp)) { duplicateScheme() }
            TclButton(Lang.translate("删除"), TclButtonType.Red, Modifier.height(28.dp)) { deleteScheme() }
        }
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton(Lang.translate("导入"), TclButtonType.Normal, Modifier.height(28.dp)) {
                importPicker.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
            TclButton(Lang.translate("导出"), TclButtonType.Normal, Modifier.height(28.dp)) {
                exportPicker.launch("tcl-layout-${activeScheme?.name ?: "scheme"}.json")
            }
        }
    }
    Spacer(Modifier.height(12.dp))

    GlassCard(title = Lang.translate("布局预览")) {
        TclText(
            Lang.translate("按住控件拖动可调整位置，点按选中；下方滑条可微调。共 ${items.count { it.visible }} 个控件。"),
            11.5f, TclColors.TextTertiary
        )
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(TclColors.fieldBg)
                .border(1.dp, TclColors.AccentPale, RoundedCornerShape(8.dp))
        ) {
            ControlPreview(
                items = items,
                selectedId = selectedId,
                tick = tick,
                onSize = { w, h -> canvasW = w; canvasH = h },
                onTap = { offset ->
                    selectedId = hitId(items, offset, canvasW, canvasH)
                    tick++
                },
                onDragStart = { offset ->
                    dragging = hitItem(items, offset, canvasW, canvasH)
                    val hit = dragging
                    if (hit != null) {
                        selectedId = hit.id
                        tick++
                    }
                },
                onDragMove = { amount ->
                    val it = dragging ?: return@ControlPreview
                    val w = canvasW.coerceAtLeast(1f)
                    val h = canvasH.coerceAtLeast(1f)
                    it.x = (it.x + amount.x / w).coerceIn(0.03f, 0.97f)
                    it.y = (it.y + amount.y / h).coerceIn(0.05f, 0.95f)
                    tick++
                },
                onDragEnd = {
                    dragging = null
                    save()
                }
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton(Lang.translate("保存布局"), TclButtonType.Theme, Modifier.height(28.dp)) {
                save()
                onToast(Lang.translate("已保存"), selectedName)
            }
            TclButton(Lang.translate("恢复默认"), TclButtonType.Normal, Modifier.height(28.dp)) {
                items = ControlLayoutStore.defaults().toMutableList()
                selectedId = null
                save()
                tick++
                onToast(Lang.translate("已恢复默认布局"), selectedName)
            }
        }
    }
    Spacer(Modifier.height(12.dp))

    GlassCard(title = Lang.translate("选中控件")) {
        if (selected == null) {
            TclText(
                Lang.translate("在预览里点按一个控件，这里会显示它可调的名称、按键、位置、大小、透明度与显隐。"),
                12f, TclColors.TextSecondary
            )
        } else {
            SettingRow(Lang.translate("名称"), Lang.translate("显示在控件上的文字")) {
                BasicTextField(
                    value = selected.label,
                    onValueChange = {
                        selected.label = it.ifBlank { selected.label }
                        tick++
                        save()
                    },
                    textStyle = TextStyle(fontSize = 12.5.sp, color = TclColors.Text),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(TclColors.fieldBg)
                        .border(1.dp, TclColors.AccentPale, RoundedCornerShape(3.dp))
                        .padding(horizontal = 8.dp)
                )
            }
            SettingRow(Lang.translate("按键"), Lang.translate("这个控件触发什么")) {
                val cur = matchOptionIndex(selected, allOptions)
                TclDropdown(
                    allOptions.map { Lang.translate(it.label) },
                    cur,
                    width = 140.dp
                ) { i ->
                    rebind(selected, allOptions[i])
                    tick++
                    save()
                }
            }
            Spacer(Modifier.height(4.dp))
            SliderRow(Lang.translate("位置 X（左→右）"), (selected.x * 100f).roundToInt().toFloat(), 3f, 97f, "%") { v ->
                selected.x = (v / 100f).coerceIn(0.03f, 0.97f); tick++; save()
            }
            SliderRow(Lang.translate("位置 Y（上→下）"), (selected.y * 100f).roundToInt().toFloat(), 5f, 95f, "%") { v ->
                selected.y = (v / 100f).coerceIn(0.05f, 0.95f); tick++; save()
            }
            SliderRow(Lang.translate("大小"), (selected.size * 100f).roundToInt().toFloat(), 60f, 180f, "%") { v ->
                selected.size = (v / 100f).coerceIn(0.6f, 1.8f); tick++; save()
            }
            SliderRow(Lang.translate("透明度"), (selected.opacity * 100f).roundToInt().toFloat(), 30f, 100f, "%") { v ->
                selected.opacity = (v / 100f).coerceIn(0.3f, 1f); tick++; save()
            }
            TclCheckbox(selected.visible, Lang.translate("在游戏中显示")) { on ->
                selected.visible = on
                tick++
                save()
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                TclButton(Lang.translate("复制"), TclButtonType.Normal, Modifier.height(26.dp)) {
                    val copy = selected.copy().apply { id = UUID.randomUUID().toString() }
                    items = items + copy
                    selectedId = copy.id
                    save()
                    tick++
                }
                TclButton(Lang.translate("删除"), TclButtonType.Red, Modifier.height(26.dp)) {
                    items = items.filterNot { it.id == selected.id }
                    selectedId = null
                    save()
                    tick++
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))

    GlassCard(title = Lang.translate("添加控件")) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton(Lang.translate("空白按钮"), TclButtonType.Normal, Modifier.height(28.dp)) {
                val it = GameControlItem(label = Lang.translate("新按钮"), x = 0.5f, y = 0.5f, size = 1f)
                items = items + it
                selectedId = it.id
                save()
                tick++
            }
            TclButton(Lang.translate("摇杆"), TclButtonType.Normal, Modifier.height(28.dp)) {
                val it = GameControlItem(label = "移动", joystick = true, x = 0.15f, y = 0.8f, size = 1.45f)
                items = items + it
                selectedId = it.id
                save()
                tick++
            }
            TclButton(Lang.translate("左键"), TclButtonType.Normal, Modifier.height(28.dp)) {
                val it = GameControlItem(label = "攻击", mouseButton = 0, repeat = true, x = 0.86f, y = 0.6f, size = 1.15f)
                items = items + it
                selectedId = it.id
                save()
                tick++
            }
            TclButton(Lang.translate("右键"), TclButtonType.Normal, Modifier.height(28.dp)) {
                val it = GameControlItem(label = "使用", mouseButton = 1, x = 0.72f, y = 0.55f, size = 1.05f)
                items = items + it
                selectedId = it.id
                save()
                tick++
            }
        }
        Spacer(Modifier.height(4.dp))
        TclText(
            Lang.translate("添加后在预览里拖动到新位置，或用上方滑条精确调整；点「保存布局」生效。"),
            11f, TclColors.TextTertiary, lineHeight = 15f
        )
    }
}

private fun rebind(item: GameControlItem, option: ControlOption) {
    item.keyCode = option.keyCode
    item.mouseButton = option.mouseButton
    item.chat = option.chat
    item.command = option.command
    item.joystick = option.joystick
    item.label = option.label
}

private fun matchOptionIndex(item: GameControlItem, options: List<ControlOption>): Int {
    val i = options.indexOfFirst { o ->
        o.keyCode == item.keyCode && o.mouseButton == item.mouseButton &&
            o.chat == item.chat && o.command == item.command && o.joystick == item.joystick
    }
    return if (i < 0) 0 else i
}

private fun hitItem(items: List<GameControlItem>, p: Offset, w: Float, h: Float): GameControlItem? =
    items.firstOrNull { it.id == hitId(items, p, w, h) }

private fun hitId(items: List<GameControlItem>, p: Offset, w: Float, h: Float): String? {
    if (w <= 0f || h <= 0f) return null
    var best: GameControlItem? = null
    var bestD = Float.MAX_VALUE
    for (it in items) {
        if (!it.visible) continue
        val d = hypot(p.x - it.x * w, p.y - it.y * h)
        if (d <= radiusOf(it, w, h) * 1.15f && d < bestD) {
            best = it
            bestD = d
        }
    }
    return best?.id
}

private fun radiusOf(item: GameControlItem, w: Float, h: Float): Float =
    (minOf(w, h) * 0.11f) * item.size.coerceIn(0.6f, 1.8f)

@Composable
private fun ControlPreview(
    items: List<GameControlItem>,
    selectedId: String?,
    tick: Int,
    onSize: (Float, Float) -> Unit,
    onTap: (Offset) -> Unit,
    onDragStart: (Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit
) {
    val accent = TclColors.Accent
    val fill = TclColors.fieldBg
    Canvas(
        Modifier
            .fillMaxSize()
            .onSizeChanged { onSize(it.width.toFloat(), it.height.toFloat()) }
            // Gesture handlers must keep a stable key: changing the key on tap/drag
            // restarts pointerInput and cancels the in-flight drag.
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onTap(it) })
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onDragStart(it) },
                    onDrag = { _, amount -> onDragMove(amount) },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() }
                )
            }
    ) {
        drawItems(items, selectedId, accent, fill)
    }
}

private fun DrawScope.drawItems(
    items: List<GameControlItem>,
    selectedId: String?,
    accent: Color,
    fillColor: Color
) {
    val w = size.width
    val h = size.height
    for (item in items) {
        if (!item.visible) continue
        val cx = item.x * w
        val cy = item.y * h
        val r = radiusOf(item, w, h)
        val body = fillColor.copy(alpha = 0.5f * item.opacity)
        val strokeColor = if (selectedId == item.id) accent else accent.copy(alpha = 0.65f)
        if (item.joystick) {
            drawCircle(color = body, radius = r * 1.18f, center = Offset(cx, cy))
            drawCircle(color = strokeColor, radius = r * 1.18f, center = Offset(cx, cy), style = Stroke(2.5f))
        } else {
            val box = androidx.compose.ui.geometry.Size(r * 2f, r * 2f)
            val corner = androidx.compose.ui.geometry.CornerRadius(r * 0.32f, r * 0.32f)
            drawRoundRect(color = body, topLeft = Offset(cx - r, cy - r), size = box, cornerRadius = corner)
            drawRoundRect(
                color = strokeColor,
                topLeft = Offset(cx - r, cy - r),
                size = box,
                cornerRadius = corner,
                style = Stroke(2.5f)
            )
        }
        if (selectedId == item.id) {
            val pad = r + 8f
            drawRoundRect(
                color = accent,
                topLeft = Offset(cx - pad, cy - pad),
                size = androidx.compose.ui.geometry.Size(pad * 2f, pad * 2f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f, 10f),
                style = Stroke(2.5f)
            )
        }
    }
}
