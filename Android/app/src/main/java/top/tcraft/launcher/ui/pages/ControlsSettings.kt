package top.tcraft.launcher.ui.pages

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.withContext
import top.tcraft.launcher.ControlLayoutStore
import top.tcraft.launcher.ControlOption
import top.tcraft.launcher.GameControlCatalog
import top.tcraft.launcher.GameControlItem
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

// In-game touch-control layout editor.
// It binds to one instance and edits the same GameControlItem list the running game renders.
// All changes persist through ControlLayoutStore.
@Composable
internal fun ControlsSettings(showDialog: (TclDialog) -> Unit, onToast: (String, String) -> Unit) {
    val context = LocalContext.current
    val instances = InstanceStore.instances
    var selectedName by remember { mutableStateOf(InstanceStore.selected?.name.orEmpty()) }
    if (selectedName.isBlank() && instances.isNotEmpty()) selectedName = instances.first().name

    var items by remember { mutableStateOf<List<GameControlItem>>(emptyList()) }
    var loaded by remember(selectedName) { mutableStateOf(false) }
    var tick by remember(selectedName) { mutableStateOf(0) }
    var selectedId by remember(selectedName) { mutableStateOf<String?>(null) }
    var dragging by remember { mutableStateOf<GameControlItem?>(null) }
    var canvasW by remember { mutableFloatStateOf(0f) }
    var canvasH by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(selectedName) {
        loaded = false
        if (selectedName.isBlank()) {
            items = emptyList()
            loaded = true
            return@LaunchedEffect
        }
        val list = withContext(Dispatchers.IO) { ControlLayoutStore.load(context, selectedName) }
        items = list.toMutableList()
        selectedId = null
        loaded = true
        tick++
    }

    val allOptions = remember { GameControlCatalog.groups().flatMap { g -> g.options } }
    fun save() {
        if (selectedName.isBlank() || items.isEmpty()) return
        ControlLayoutStore.save(context, selectedName, items)
    }
    val selected = items.firstOrNull { it.id == selectedId }

    PageHeader(
        Lang.translate("控制"),
        Lang.translate("为每个实例配置游戏内触控控件的位置、大小、透明度与按键；保存后下次启动游戏生效。")
    )

    GlassCard(title = Lang.translate("实例")) {
        SettingRow(Lang.translate("编辑对象"), Lang.translate("选择要调整触控布局的实例")) {
            if (instances.isEmpty()) {
                TclText(Lang.translate("还没有实例，先去「下载」装一个版本。"), 11.5f, TclColors.TextTertiary)
            } else {
                val names = instances.map { it.name }
                val index = names.indexOf(selectedName).coerceAtLeast(0)
                TclDropdown(names, index, width = 160.dp) { i ->
                    selectedName = names[i]
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))

    if (selectedName.isBlank() || !loaded) {
        GlassCard {
            TclText(
                Lang.translate("选择一个实例后，这里会显示并调整它的触控布局。"),
                12f, TclColors.TextSecondary
            )
        }
        return
    }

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
                onDragEnd = { dragging = null }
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
                }
            }
            Spacer(Modifier.height(4.dp))
            SliderRow(Lang.translate("位置 X（左→右）"), (selected.x * 100f).roundToInt().toFloat(), 3f, 97f, "%") { v ->
                selected.x = (v / 100f).coerceIn(0.03f, 0.97f); tick++
            }
            SliderRow(Lang.translate("位置 Y（上→下）"), (selected.y * 100f).roundToInt().toFloat(), 5f, 95f, "%") { v ->
                selected.y = (v / 100f).coerceIn(0.05f, 0.95f); tick++
            }
            SliderRow(Lang.translate("大小"), (selected.size * 100f).roundToInt().toFloat(), 60f, 180f, "%") { v ->
                selected.size = (v / 100f).coerceIn(0.6f, 1.8f); tick++
            }
            SliderRow(Lang.translate("透明度"), (selected.opacity * 100f).roundToInt().toFloat(), 30f, 100f, "%") { v ->
                selected.opacity = (v / 100f).coerceIn(0.3f, 1f); tick++
            }
            TclCheckbox(selected.visible, Lang.translate("在游戏中显示")) { on ->
                selected.visible = on
                tick++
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
    Canvas(
        Modifier
            .fillMaxSize()
            .onSizeChanged { onSize(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(tick) {
                detectTapGestures(onTap = { onTap(it) })
            }
            .pointerInput(selectedId) {
                detectDragGestures(
                    onDragStart = { onDragStart(it) },
                    onDrag = { _, amount -> onDragMove(amount) },
                    onDragEnd = { onDragEnd() }
                )
            }
    ) {
        drawItems(items, selectedId)
    }
}

private fun DrawScope.drawItems(items: List<GameControlItem>, selectedId: String?) {
    val w = size.width
    val h = size.height
    val accent = Color(0xFFD6BE86)
    for (item in items) {
        if (!item.visible) continue
        val cx = item.x * w
        val cy = item.y * h
        val r = radiusOf(item, w, h)
        val fillColor = Color(0x76181410).copy(alpha = 0.5f * item.opacity)
        val strokeColor = if (selectedId == item.id) accent else Color(0xBBD6BE86)
        if (item.joystick) {
            drawCircle(color = fillColor, radius = r * 1.18f, center = Offset(cx, cy))
            drawCircle(color = strokeColor, radius = r * 1.18f, center = Offset(cx, cy), style = Stroke(2.5f))
        } else {
            val box = androidx.compose.ui.geometry.Size(r * 2f, r * 2f)
            val corner = androidx.compose.ui.geometry.CornerRadius(r * 0.32f, r * 0.32f)
            drawRoundRect(color = fillColor, topLeft = Offset(cx - r, cy - r), size = box, cornerRadius = corner)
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
