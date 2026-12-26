package top.tcraft.launcher

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import top.tcraft.launcher.ui.theme.TclColors

class ControlLayoutEditorActivity : ComponentActivity() {

    private lateinit var controlView: GameControlView
    private lateinit var status: TextView
    private lateinit var orb: ImageView
    private lateinit var panelScrim: View
    private lateinit var toolsPanel: LinearLayout
    private lateinit var toolsScroll: android.widget.ScrollView
    private lateinit var editorRoot: FrameLayout
    private var panelOpen = false
    private var previewMode = false
    private var simulatedMouse = false
    private var simulatedGamepad = false
    private var discardOnExit = false
    private var orbDownRawX = 0f
    private var orbDownRawY = 0f
    private var orbStartTx = 0f
    private var orbStartTy = 0f
    private var orbDragged = false
    private val dialogs = ArrayList<TclEditorDialog>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.rgb(18, 20, 24)))

        val root = FrameLayout(this)
        editorRoot = root
        addWallpaper(root)

        val schemeId = intent.getStringExtra(EXTRA_SCHEME_ID).orEmpty()
        controlView = GameControlView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            inputEnabled = true
            controlsVisible = true
            editMode = true
            applyOptions(this@ControlLayoutEditorActivity)
            prepareEditor()
            bindScheme(schemeId)
            onEdited = { updateStatus() }
            onSelectionChanged = { updateStatus() }
            onItemLongPress = { showItemMenu() }
        }
        root.addView(controlView, FrameLayout.LayoutParams(-1, -1))

        status = TextView(this).apply {
            setTextColor(TclColors.Text.toArgb())
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = GradientDrawable().apply {
                cornerRadius = dp(7).toFloat()
                setColor(TclColors.DialogBg.toArgb())
                setStroke(dp(1), TclColors.CardBorder.toArgb())
            }
            elevation = dp(8).toFloat()
        }
        root.addView(
            status,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.START
            ).apply { topMargin = dp(14); marginStart = dp(14) }
        )

        panelScrim = View(this).apply {
            setBackgroundColor(Color.argb(70, 0, 0, 0))
            isClickable = true
            visibility = View.GONE
            alpha = 0f
            setOnClickListener { closePanel() }
        }
        root.addView(panelScrim, FrameLayout.LayoutParams(-1, -1))

        toolsPanel = buildToolsPanel()
        toolsScroll = android.widget.ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            visibility = View.GONE
            alpha = 0f
            addView(toolsPanel, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        root.addView(
            toolsScroll,
            FrameLayout.LayoutParams(dp(322), minOf(dp(430), resources.displayMetrics.heightPixels - dp(150)),
                Gravity.BOTTOM or Gravity.END)
                .apply { bottomMargin = dp(84); marginEnd = dp(16) }
        )

        orb = ImageView(this).apply {
            setImageResource(R.drawable.ic_tcraft_orb)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = dp(8)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(38, 255, 248, 230))
                setStroke(dp(1), TclColors.Accent.toArgb())
            }
            elevation = dp(10).toFloat()
            alpha = 0.94f
            contentDescription = Lang.translate("编辑工具")
            isClickable = true
            setOnTouchListener { v, event -> handleOrbTouch(v, event) }
        }
        root.addView(
            orb,
            FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM or Gravity.END)
                .apply { bottomMargin = dp(18); marginEnd = dp(18) }
        )

        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (panelOpen) closePanel() else finishWithSave()
            }
        })
        updateStatus()
        root.post { restoreOrbPosition() }
    }

    private fun orbPrefs() = getSharedPreferences("editor_orb", MODE_PRIVATE)

    private fun orbBounds(): Pair<Int, Int> {
        val baseX = maxOf(0, editorRoot.width - orb.width - dp(18))
        val baseY = maxOf(0, editorRoot.height - orb.height - dp(18))
        return baseX to baseY
    }

    private fun restoreOrbPosition() {
        if (!::orb.isInitialized || editorRoot.width <= 0) return
        val (baseX, baseY) = orbBounds()
        val maxX = maxOf(1, editorRoot.width - orb.width)
        val maxY = maxOf(1, editorRoot.height - orb.height)
        val rx = orbPrefs().getFloat("x", -1f)
        val ry = orbPrefs().getFloat("y", -1f)
        if (rx in 0f..1f) orb.translationX = (rx * maxX - baseX).coerceIn(-baseX.toFloat(), 0f)
        if (ry in 0f..1f) orb.translationY = (ry * maxY - baseY).coerceIn(-baseY.toFloat(), 0f)
    }

    private fun saveOrbPosition() {
        val (baseX, baseY) = orbBounds()
        val maxX = maxOf(1, editorRoot.width - orb.width)
        val maxY = maxOf(1, editorRoot.height - orb.height)
        orbPrefs().edit()
            .putFloat("x", ((baseX + orb.translationX) / maxX).coerceIn(0f, 1f))
            .putFloat("y", ((baseY + orb.translationY) / maxY).coerceIn(0f, 1f))
            .apply()
    }

    private fun handleOrbTouch(v: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                orbDownRawX = event.rawX
                orbDownRawY = event.rawY
                orbStartTx = orb.translationX
                orbStartTy = orb.translationY
                orbDragged = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - orbDownRawX
                val dy = event.rawY - orbDownRawY
                if (!orbDragged && kotlin.math.hypot(dx, dy) > dp(8)) orbDragged = true
                if (orbDragged) {
                    val (baseX, baseY) = orbBounds()
                    orb.translationX = (orbStartTx + dx).coerceIn(-baseX.toFloat(), 0f)
                    orb.translationY = (orbStartTy + dy).coerceIn(-baseY.toFloat(), 0f)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (orbDragged) {
                    saveOrbPosition()
                    return true
                }
                if (event.actionMasked == MotionEvent.ACTION_UP) {
                    v.performClick()
                    togglePanel()
                }
                return true
            }
        }
        return false
    }

    private fun addWallpaper(root: FrameLayout) {
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        val file = WallpaperStore.current(this)
        val bitmap = file?.let {
            runCatching {
                val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeFile(it.absolutePath, options)
            }.getOrNull()
        }
        if (bitmap != null) image.setImageDrawable(BitmapDrawable(resources, bitmap))
        else image.setImageResource(R.drawable.wallpaper)
        image.alpha = WallpaperStore.opacity() / 100f
        root.addView(image, FrameLayout.LayoutParams(-1, -1))
        val dim = View(this).apply {
            setBackgroundColor(Color.BLACK)
            alpha = (WallpaperStore.dim() / 100f + 0.34f).coerceAtMost(0.88f)
        }
        root.addView(dim, FrameLayout.LayoutParams(-1, -1))
    }

    private fun buildToolsPanel(): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(10))
            background = TclEditorDialog.cardBackground(this@ControlLayoutEditorActivity)
            elevation = dp(18).toFloat()
            visibility = View.GONE
            alpha = 0f
            scaleX = 0.9f
            scaleY = 0.9f
            pivotX = 1f
            pivotY = 1f
            isClickable = true
        }
        panel.addView(TclEditorDialog.titleView(this, "编辑器菜单"))
        panel.addView(TclEditorDialog.divider(this))
        fun menuRow(label: String, action: () -> Unit) {
            panel.addView(TclEditorDialog.row(this, label).apply {
                setOnClickListener { closePanel(); action() }
            })
        }
        fun menuSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
            panel.addView(TclEditorDialog.switchRow(this, label, checked, onChange))
        }
        panel.addView(TclEditorDialog.section(this, "添加"))
        menuRow("添加按钮") { showCatalog(rebind = false) }
        menuRow("添加文本框") { addTextBox() }
        menuRow("添加摇杆") { quickAdd("摇杆"); updateStatus() }
        menuRow("虚拟键盘") { showVirtualKeyboard(rebind = false) }
        panel.addView(TclEditorDialog.section(this, "外观"))
        menuRow("控件外观列表") { requireSelected { showWidgetEditor(WIDGET_STYLE) } }
        menuRow("摇杆样式列表") { requireSelected { showWidgetEditor(WIDGET_JOYSTICK) } }
        panel.addView(TclEditorDialog.section(this, "预览"))
        menuSwitch("预览控制布局", previewMode) { setPreviewMode(it) }
        menuSwitch("正在使用实体鼠标", simulatedMouse) { simulatedMouse = it; syncSimulatedDevices() }
        menuSwitch("正在使用手柄", simulatedGamepad) { simulatedGamepad = it; syncSimulatedDevices() }
        menuSwitch("控件吸附", controlView.editorSnapEnabled()) { controlView.setEditorSnap(it) }
        menuSwitch("所有控件层范围吸附", controlView.editorCrossGroup()) { controlView.setEditorCrossGroup(it) }
        menuSwitch("小范围吸附", controlView.editorSnapAdjacentOnly()) { controlView.setEditorSnapAdjacentOnly(it) }
        val groups: List<Pair<String, List<Pair<String, () -> Unit>>>> = listOf(
            "编辑" to listOf(
                "完成" to { finishWithSave() },
                "添加" to { showCatalog(rebind = false) },
                "按键" to { requireSelected { showCatalog(rebind = true) } },
                "属性" to { requireSelected { showProperties() } },
                "连击" to { requireSelected { controlView.setSelectedRepeat(!controlView.selectedRepeat()) } },
                "透明度" to { requireSelected { showOpacity() } },
                "删除" to { controlView.removeSelected(); updateStatus() },
                "撤销" to {
                    if (controlView.canUndo()) { controlView.undo(); updateStatus() }
                    else showToast(Lang.translate("没有可撤销的操作"))
                },
                "重做" to {
                    if (controlView.canRedo()) { controlView.redo(); updateStatus() }
                    else showToast(Lang.translate("没有可重做的操作"))
                },
                "网格" to { controlView.toggleEditorGrid(); updateStatus() },
                "重置" to { confirmReset() },
                "收起" to { closePanel() }
            ),
            "控件" to listOf(
                "缩小" to { controlView.scaleSelected(0.9f); updateStatus() },
                "放大" to { controlView.scaleSelected(1.1f); updateStatus() },
                "左键" to { quickAdd("左键"); updateStatus() },
                "右键" to { quickAdd("右键"); updateStatus() },
                "摇杆" to { quickAdd("摇杆"); updateStatus() },
                "空白按钮" to { quickAdd("空白按钮"); updateStatus() },
                "虚拟键盘" to { showVirtualKeyboard(rebind = false) }
            )
        )
        groups.forEach { (section, tools) ->
            panel.addView(TclEditorDialog.section(this, section))
            var row: LinearLayout? = null
            tools.forEachIndexed { index, (label, action) ->
                if (index % 3 == 0) {
                    row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    panel.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                }
                val button = TclEditorDialog.actionButton(this, label) {
                    closePanel()
                    action()
                }
                row?.addView(
                    button,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = if (index % 3 == 2) 0 else dp(6)
                        topMargin = dp(6)
                    }
                )
            }
        }
        panel.addView(TclEditorDialog.section(this, "保存"))
        menuRow("保存") { controlView.save(); showToast(Lang.translate("已保存")) }
        menuRow("保存并退出") { finishWithSave() }
        menuRow("直接退出") { exitWithoutSave() }
        return panel
    }

    private fun setPreviewMode(value: Boolean) {
        previewMode = value
        controlView.setEditorPreview(value)
        updateStatus()
    }

    private fun syncSimulatedDevices() {
        controlView.setExternalAutoHide(simulatedMouse || simulatedGamepad)
        updateStatus()
    }

    private fun addTextBox() {
        controlView.addItem(GameControlItem(label = "文本框", x = 0.5f, y = 0.5f, style = 2))
        updateStatus()
        showWidgetEditor(WIDGET_INFO)
    }

    private fun togglePanel() {
        if (panelOpen) closePanel() else openPanel()
    }

    private fun openPanel() {
        panelOpen = true
        panelScrim.visibility = View.VISIBLE
        panelScrim.alpha = 0f
        toolsScroll.visibility = View.VISIBLE
        toolsScroll.alpha = 1f
        toolsPanel.visibility = View.VISIBLE
        toolsPanel.translationY = dp(16).toFloat()
        panelScrim.animate().alpha(1f).setDuration(170).start()
        toolsPanel.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(240)
            .setInterpolator(DecelerateInterpolator(1.6f))
            .start()
    }

    private fun closePanel() {
        if (!panelOpen) return
        panelOpen = false
        panelScrim.animate().alpha(0f).setDuration(140)
            .withEndAction { panelScrim.visibility = View.GONE }.start()
        toolsScroll.animate().alpha(0f).setDuration(160)
            .withEndAction { toolsScroll.visibility = View.GONE }.start()
        toolsPanel.animate()
            .alpha(0f)
            .scaleX(0.9f)
            .scaleY(0.9f)
            .translationY(dp(16).toFloat())
            .setDuration(160)
            .withEndAction { toolsPanel.visibility = View.GONE }
            .start()
    }

    private fun quickAdd(kind: String) {
        val item = when (kind) {
            "左键" -> GameControlItem(label = "攻击", mouseButton = 0, repeat = true, x = 0.86f, y = 0.60f, size = 1.15f)
            "右键" -> GameControlItem(label = "使用", mouseButton = 1, x = 0.72f, y = 0.55f, size = 1.05f)
            "摇杆" -> GameControlItem(label = "移动", joystick = true, x = 0.15f, y = 0.80f, size = 1.45f)
            else -> GameControlItem(label = Lang.translate("新按钮"), x = 0.5f, y = 0.5f)
        }
        controlView.addItem(item)
    }

    private fun updateStatus() {
        if (!::status.isInitialized || !::controlView.isInitialized) return
        val visible = controlView.itemsSnapshot().count { it.visible }
        val chosen = controlView.selectedLabel()
        val head = if (chosen.isBlank()) Lang.translate("全屏编辑布局") else "${Lang.translate("选中")}：$chosen"
        status.text = head + " · ${Lang.translate("控件")} $visible" +
            (if (controlView.editorGridEnabled()) " · ${Lang.translate("网格")}" else "") +
            "\n" + Lang.translate("长按控件可编辑或删除") + " · " + Lang.translate("拖动悬浮球")
    }

    private fun finishWithSave() {
        discardOnExit = false
        controlView.save()
        setResult(RESULT_OK)
        finish()
    }

    private fun exitWithoutSave() {
        TclEditorDialog.show(
            this,
            title = "直接退出",
            message = "直接退出将丢失本次未保存的修改。",
            positive = "直接退出" to {
                discardOnExit = true
                setResult(RESULT_CANCELED)
                finish()
            },
            negative = "取消" to {}
        )?.let { trackDialog(it) }
    }

    private fun showItemMenu() {
        showWidgetEditor()
    }

    private fun widgetTriggerName(item: GameControlItem): String = when {
        item.isMouse -> Lang.translate(listOf("左键", "右键", "中键").getOrElse(item.mouseButton) { "鼠标键" })
        item.chat -> Lang.translate("聊天")
        item.command -> Lang.translate("命令")
        item.joystick -> Lang.translate(if (item.directionStyle == 1) "方向键" else "摇杆")
        item.keyboard -> Lang.translate("虚拟键盘")
        item.keyCode != KeyEvent.KEYCODE_UNKNOWN -> Lang.translate(GameControlCatalog.displayLabel(item.keyCode))
        else -> Lang.translate("未指定")
    }

    // Category rail, live property pages and an action bar.
    private fun showWidgetEditor(category: Int = WIDGET_INFO) {
        val item = controlView.selected() ?: return
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val upper = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(upper, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(200)))
        val rail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(8), 0)
        }
        upper.addView(rail, LinearLayout.LayoutParams(dp(104), LinearLayout.LayoutParams.MATCH_PARENT))
        val bodyScroll = android.widget.ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        bodyScroll.addView(body, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        upper.addView(bodyScroll, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        val categories = ArrayList<Pair<String, Int>>()
        categories.add("基本信息" to WIDGET_INFO)
        if (!item.joystick) categories.add("点击事件" to WIDGET_EVENT)
        categories.add("控件样式" to WIDGET_STYLE)
        if (item.joystick) categories.add("摇杆配置" to WIDGET_JOYSTICK)
        var current = when {
            category == WIDGET_JOYSTICK && !item.joystick -> WIDGET_INFO
            category == WIDGET_EVENT && item.joystick -> WIDGET_JOYSTICK
            else -> category
        }
        var dialogRef: TclEditorDialog? = null

        var renderBody: () -> Unit = {}
        fun renderRail() {
            rail.removeAllViews()
            categories.forEach { (label, key) ->
                rail.addView(TclEditorDialog.row(this, label, key == current).apply {
                    setOnClickListener {
                        current = key
                        renderRail()
                        renderBody()
                    }
                })
            }
        }
        fun valueRow(label: String, value: String, highlight: Boolean = false, onClick: () -> Unit) {
            val text = if (value.isEmpty()) Lang.translate(label) else Lang.translate(label) + "：" + value
            body.addView(TclEditorDialog.row(this, text, highlight, raw = true).apply {
                setOnClickListener { onClick() }
            })
        }
        fun optionRow(label: String, selected: Boolean, onPick: () -> Unit) {
            body.addView(TclEditorDialog.row(this, (if (selected) "✓ " else "") + Lang.translate(label), selected, raw = true).apply {
                setOnClickListener { onPick() }
            })
        }
        fun switch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
            body.addView(TclEditorDialog.switchRow(this, label, checked) { value ->
                onChange(value)
                renderBody()
            })
        }
        fun slider(label: String, min: Int, max: Int, cur: Int, unit: String, assign: (Int) -> Unit) {
            val title = Lang.translate(label)
            val tv = TextView(this).apply {
                text = "$title  $cur$unit"
                setTextColor(TclColors.AccentDark.toArgb())
                textSize = 12f
                setPadding(0, dp(8), 0, 0)
            }
            val seek = SeekBar(this).apply {
                this.max = max - min
                progress = (cur - min).coerceIn(0, max - min)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        val v = p + min
                        tv.text = "$title  $v$unit"
                        if (fromUser) {
                            assign(v)
                            controlView.refreshEdited()
                        }
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) { controlView.pushHistory() }
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            body.addView(tv)
            body.addView(seek, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

        renderBody = {
            body.removeAllViews()
            when (current) {
                WIDGET_INFO -> {
                    val nameEdit = EditText(this).apply {
                        setText(item.label)
                        setTextColor(TclColors.Text.toArgb())
                        textSize = 13f
                        hint = Lang.translate("名称")
                        setHintTextColor(TclColors.TextTertiary.toArgb())
                        background = GradientDrawable().apply {
                            cornerRadius = dp(4).toFloat()
                            setColor(TclColors.fieldBg.toArgb())
                            setStroke(dp(1), TclColors.AccentPale.toArgb())
                        }
                        setPadding(dp(10), dp(9), dp(10), dp(9))
                    }
                    var namePushed = false
                    nameEdit.addTextChangedListener(object : android.text.TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: android.text.Editable?) {
                            if (!namePushed) {
                                controlView.pushHistory()
                                namePushed = true
                            }
                            item.label = s.toString()
                            controlView.refreshEdited()
                            updateStatus()
                        }
                    })
                    body.addView(nameEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                    slider("X 坐标", 3, 97, (item.x * 100).toInt(), "%") { item.x = it / 100f }
                    slider("Y 坐标", 5, 95, (item.y * 100).toInt(), "%") { item.y = it / 100f }
                    slider("大小", 60, 180, (item.size * 100).toInt(), "%") { item.size = it / 100f }
                    valueRow("可见场景", Lang.translate(if (item.visible) "游戏内可见" else "隐藏")) {
                        item.visible = !item.visible
                        controlView.notifyEdited()
                        renderBody()
                    }
                    body.addView(TclEditorDialog.section(this, "视图组"))
                    body.addView(TclEditorDialog.note(this, "仅影响编辑时的吸附分组"))
                    WIDGET_GROUPS.forEachIndexed { index, group ->
                        optionRow(WIDGET_GROUP_LABELS[index], item.group == group) {
                            item.group = group
                            controlView.notifyEdited()
                            renderBody()
                        }
                    }
                }
                WIDGET_EVENT -> {
                    valueRow("触发键值", widgetTriggerName(item)) {
                        dialogRef?.dismiss()
                        showVirtualKeyboard(rebind = true)
                    }
                    valueRow("添加新的触发键值", "") {
                        dialogRef?.dismiss()
                        showCatalog(rebind = true)
                    }
                    valueRow("清除触发键值", "") {
                        controlView.rebindSelected(ControlOption(label = item.label))
                        renderBody()
                    }
                    switch("可开关", item.repeat) { controlView.setSelectedRepeat(it) }
                    body.addView(TclEditorDialog.section(this, "启动器事件"))
                    listOf(
                        Triple("鼠标左键", 0, "左键"),
                        Triple("鼠标右键", 1, "右键"),
                        Triple("鼠标中键", 2, "中键")
                    ).forEach { (label, button, name) ->
                        optionRow(label, item.mouseButton == button) {
                            controlView.rebindSelected(ControlOption(mouseButton = button, label = name))
                            renderBody()
                        }
                    }
                    optionRow("发送文本", item.chat) {
                        controlView.rebindSelected(ControlOption(chat = true, label = "聊天"))
                        renderBody()
                    }
                    optionRow("命令", item.command) {
                        controlView.rebindSelected(ControlOption(command = true, label = "命令"))
                        renderBody()
                    }
                    optionRow("虚拟键盘", item.keyboard) {
                        controlView.rebindSelected(ControlOption(keyboard = true, label = "虚拟键盘"))
                        renderBody()
                    }
                }
                WIDGET_STYLE -> {
                    body.addView(TclEditorDialog.section(this, "控件样式"))
                    listOf("圆角", "圆形", "方形").forEachIndexed { index, label ->
                        optionRow(label, item.style == index) {
                            item.style = index
                            controlView.notifyEdited()
                            renderBody()
                        }
                    }
                    slider("整体不透明度", 30, 100, (item.opacity * 100).toInt(), "%") { item.opacity = it / 100f }
                }
                WIDGET_JOYSTICK -> {
                    body.addView(TclEditorDialog.section(this, "移动样式"))
                    optionRow("摇杆", item.directionStyle == 0) {
                        item.directionStyle = 0
                        item.label = "摇杆"
                        controlView.notifyEdited()
                        renderBody()
                    }
                    optionRow("方向键", item.directionStyle == 1) {
                        item.directionStyle = 1
                        item.label = "方向键"
                        controlView.notifyEdited()
                        renderBody()
                    }
                    slider("摇杆大小", 60, 180, (item.size * 100).toInt(), "%") { item.size = it / 100f }
                }
            }
            updateStatus()
        }

        fun addAction(button: TextView) {
            actions.addView(button, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            })
        }
        addAction(TclEditorDialog.actionButton(this, "删除") {
            dialogRef?.dismiss()
            controlView.removeSelected()
            updateStatus()
        })
        addAction(TclEditorDialog.actionButton(this, "复制控件") {
            dialogRef?.dismiss()
            controlView.addItem(item.copy().apply {
                id = java.util.UUID.randomUUID().toString()
                x = (x + 0.04f).coerceAtMost(0.95f)
                y = (y + 0.04f).coerceAtMost(0.95f)
            })
            updateStatus()
        })
        addAction(TclEditorDialog.actionButton(this, "关闭", true) { dialogRef?.dismiss() })

        renderRail()
        renderBody()
        dialogRef = TclEditorDialog.show(
            this,
            title = "编辑控件",
            content = root,
            widthDp = 520,
            contentHeightDp = 200,
            footer = actions
        )
        dialogRef?.let { trackDialog(it) }
    }

    private fun requireSelected(action: () -> Unit) {
        if (controlView.selectedLabel().isBlank()) {
            showToast(Lang.translate("请先选中一个控件"))
        } else action()
    }

    private fun showToast(text: String) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show()
    }

    private val keyboardMain = listOf(
        listOf("Esc", "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12"),
        listOf("`", "1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "-", "=", "退格"),
        listOf("Tab", "Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P", "[", "]", "\\"),
        listOf("Caps", "A", "S", "D", "F", "G", "H", "J", "K", "L", ";", "'", "回车"),
        listOf("Shift", "Z", "X", "C", "V", "B", "N", "M", ",", ".", "/"),
        listOf("Ctrl", "Alt", "空格", "Alt", "Ctrl")
    )

    private val keyboardEdit = listOf(
        listOf("Ins", "Home", "PgUp"),
        listOf("↑"),
        listOf("←", "↓", "→"),
        listOf("End", "PgDn", "Caps", "Tab")
    )

    private fun showVirtualKeyboard(rebind: Boolean) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        content.addView(tabs, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(body, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        var page = 0
        var dialogRef: TclEditorDialog? = null
        fun render() {
            tabs.removeAllViews()
            listOf("主键盘", "编辑键盘").forEachIndexed { index, label ->
                val tab = TclEditorDialog.tab(this, label, index == page, 1f)
                tab.setOnClickListener { page = index; render() }
                tabs.addView(tab)
            }
            body.removeAllViews()
            (if (page == 0) keyboardMain else keyboardEdit).forEach { keys ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                keys.forEach { label ->
                    val key = TclEditorDialog.key(this, label, 1f)
                    key.setOnClickListener {
                        val option = GameControlCatalog.optionForLabel(label) ?: return@setOnClickListener
                        if (rebind) controlView.rebindSelected(option) else controlView.addFromOption(option)
                        dialogRef?.dismiss()
                        updateStatus()
                    }
                    row.addView(key)
                }
                body.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = dp(3)
                })
            }
        }
        render()
        dialogRef = TclEditorDialog.show(
            this,
            title = if (rebind) "按键" else "添加",
            content = content,
            negative = "取消" to {}
        )
        dialogRef?.let { trackDialog(it) }
    }

    private fun showCatalog(rebind: Boolean) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        val current = controlView.selected()
        var dialogRef: TclEditorDialog? = null
        content.addView(
            TclEditorDialog.row(this, "虚拟键盘", highlight = true).apply {
                setOnClickListener {
                    dialogRef?.dismiss()
                    showVirtualKeyboard(rebind)
                }
            }
        )
        GameControlCatalog.groups().forEach { group ->
            content.addView(TclEditorDialog.section(this, group.title))
            group.options.forEach { option ->
                val same = current != null && current.keyCode == option.keyCode &&
                    current.mouseButton == option.mouseButton && current.chat == option.chat &&
                    current.command == option.command && current.joystick == option.joystick &&
                    current.keyboard == option.keyboard &&
                    current.directionStyle == option.directionStyle
                content.addView(
                    TclEditorDialog.row(
                        this,
                        (if (same) "✓ " else "") + Lang.translate(option.label),
                        same,
                        raw = true
                    ).apply {
                        setOnClickListener {
                            if (rebind) controlView.rebindSelected(option) else controlView.addFromOption(option)
                            dialogRef?.dismiss()
                            updateStatus()
                        }
                    }
                )
            }
        }
        dialogRef = TclEditorDialog.show(
            this,
            title = if (rebind) "按键" else "添加",
            content = content,
            negative = "取消" to {}
        )
        dialogRef?.let { trackDialog(it) }
    }

    private fun showProperties() {
        val item = controlView.selected() ?: return
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        val nameEdit = EditText(this).apply {
            setText(item.label)
            setTextColor(TclColors.Text.toArgb())
            textSize = 13f
            hint = Lang.translate("名称")
            setHintTextColor(TclColors.TextTertiary.toArgb())
            background = GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(TclColors.fieldBg.toArgb())
                setStroke(dp(1), TclColors.AccentPale.toArgb())
            }
            setPadding(dp(10), dp(9), dp(10), dp(9))
        }
        panel.addView(nameEdit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val applies = ArrayList<() -> Unit>()
        var dialogRef: TclEditorDialog? = null

        fun valueRow(label: String, value: String, onClick: () -> Unit): TextView {
            val row = TclEditorDialog.row(this, if (value.isEmpty()) label else "$label：$value")
            row.setOnClickListener { onClick() }
            panel.addView(row)
            return row
        }
        valueRow(Lang.translate("控件样式"), Lang.translate(listOf("圆角", "圆形", "方形")[item.style.coerceIn(0, 2)])) {
            dialogRef?.dismiss()
            TclEditorDialog.show(
                this, title = "控件样式",
                items = listOf("圆角", "圆形", "方形"),
                onItem = { i -> item.style = i; controlView.notifyEdited(); updateStatus() },
                negative = "取消" to {}
            )?.let { trackDialog(it) }
        }
        valueRow(Lang.translate("视图组"), Lang.translate(item.group)) {
            dialogRef?.dismiss()
            TclEditorDialog.show(
                this, title = "视图组",
                message = "仅影响编辑时的吸附分组",
                items = WIDGET_GROUP_LABELS,
                onItem = { i -> item.group = WIDGET_GROUPS[i]; controlView.notifyEdited() },
                negative = "取消" to {}
            )?.let { trackDialog(it) }
        }
        if (item.joystick) {
            valueRow(Lang.translate("移动样式"), Lang.translate(if (item.directionStyle == 1) "方向键" else "摇杆")) {
                dialogRef?.dismiss()
                TclEditorDialog.show(
                    this, title = "移动样式",
                    items = listOf("摇杆", "方向键"),
                    onItem = { i ->
                        item.directionStyle = i
                        item.label = Lang.translate(if (i == 1) "方向键" else "摇杆")
                        controlView.notifyEdited()
                        updateStatus()
                    },
                    negative = "取消" to {}
                )?.let { trackDialog(it) }
            }
        }
        lateinit var visibleRow: TextView
        visibleRow = valueRow(Lang.translate("在游戏中显示"), Lang.translate(if (item.visible) "显示" else "隐藏")) {
            item.visible = !item.visible
            controlView.notifyEdited()
            visibleRow.text = "${Lang.translate("在游戏中显示")}：${Lang.translate(if (item.visible) "显示" else "隐藏")}"
        }
        valueRow(Lang.translate("复制控件"), "") {
            dialogRef?.dismiss()
            controlView.addItem(item.copy().apply { id = java.util.UUID.randomUUID().toString() })
            updateStatus()
        }

        fun slider(label: String, min: Int, max: Int, cur: Int, unit: String, assign: (Int) -> Unit) {
            val holder = intArrayOf(cur)
            val tv = TextView(this).apply {
                text = "$label  $cur$unit"
                setTextColor(TclColors.AccentDark.toArgb())
                textSize = 12f
                setPadding(0, dp(8), 0, 0)
            }
            val seek = SeekBar(this).apply {
                this.max = max - min
                progress = (cur - min).coerceIn(0, max - min)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        holder[0] = p + min
                        tv.text = "$label  ${holder[0]}$unit"
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            panel.addView(tv)
            panel.addView(seek, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            applies.add { assign(holder[0]) }
        }
        slider(Lang.translate("位置 X"), 3, 97, (item.x * 100).toInt(), "%") { item.x = it / 100f }
        slider(Lang.translate("位置 Y"), 5, 95, (item.y * 100).toInt(), "%") { item.y = it / 100f }
        slider(Lang.translate("大小"), 60, 180, (item.size * 100).toInt(), "%") { item.size = it / 100f }
        slider(Lang.translate("透明度"), 30, 100, (item.opacity * 100).toInt(), "%") { item.opacity = it / 100f }

        dialogRef = TclEditorDialog.show(
            this, title = "属性", content = panel,
            positive = "保存" to {
                item.label = nameEdit.text.toString().ifBlank { item.label }
                applies.forEach { it() }
                controlView.notifyEdited()
                updateStatus()
            },
            negative = "取消" to {}
        )
        dialogRef?.let { trackDialog(it) }
    }

    private fun showOpacity() {
        val values = listOf(0.3f, 0.5f, 0.7f, 0.85f, 1f)
        TclEditorDialog.show(
            this,
            title = "透明度",
            items = values.map { "${(it * 100).toInt()}%" },
            onItem = { i -> controlView.setSelectedOpacity(values[i]); updateStatus() },
            negative = "取消" to {}
        )?.let { trackDialog(it) }
    }

    private fun confirmReset() {
        TclEditorDialog.show(
            this,
            title = "重置控件",
            message = "恢复默认控件布局？当前布局会被覆盖。",
            positive = "重置" to { controlView.resetLayout(); updateStatus() },
            negative = "取消" to {}
        )?.let { trackDialog(it) }
    }

    private fun trackDialog(dialog: TclEditorDialog) {
        dialogs.add(dialog)
    }

    private fun closeDialogs() {
        dialogs.forEach { runCatching { it.dismiss() } }
        dialogs.clear()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onPause() {
        if (::controlView.isInitialized && !discardOnExit) controlView.save()
        closeDialogs()
        super.onPause()
    }

    companion object {
        const val EXTRA_SCHEME_ID = "tcl_scheme_id"
        private const val WIDGET_INFO = 0
        private const val WIDGET_EVENT = 1
        private const val WIDGET_STYLE = 2
        private const val WIDGET_JOYSTICK = 3
        private val WIDGET_GROUPS = listOf("默认", "战斗", "建造", "菜单")
        private val WIDGET_GROUP_LABELS = listOf(
            "默认（基础控件）", "战斗（攻击与瞄准）", "建造（放置与合成）", "菜单（界面操作）"
        )
    }
}
