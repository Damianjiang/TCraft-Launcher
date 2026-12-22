package top.tcraft.launcher

import android.content.Context
import com.tungsten.fclauncher.keycodes.FCLKeycodes

object GameMenuOptions {
    const val FORCE_RESOLUTION = "menuForceResolution"
    const val FORCE_RESOLUTION_WIDTH = "menuForceWidth"
    const val FORCE_RESOLUTION_HEIGHT = "menuForceHeight"
    const val WINDOW_SCALE = "menuWindowScale"
    const val CURSOR_OFFSET = "menuCursorOffset"
    const val MOUSE_SIZE = "menuMouseSize"
    const val MOUSE_OFFSET_X = "menuMouseOffsetX"
    const val MOUSE_OFFSET_Y = "menuMouseOffsetY"
    const val PHYSICAL_MOUSE = "menuPhysicalMouse"
    const val MOUSE_MOVE_MODE = "menuMouseMoveMode"
    const val CAPTURE_POINTER_KEY = "menuCapturePointerKey"
    const val CAPTURE_POINTER_MODIFIER = "menuCapturePointerModifier"
    const val IME_TOGGLE_KEY = "menuImeToggleKey"
    const val IME_TOGGLE_MODIFIER = "menuImeToggleModifier"
    const val DISABLE_GESTURE = "menuDisableGesture"
    const val GESTURE_MODE = "menuGestureMode"
    const val DISABLE_LEFT_TOUCH = "menuDisableLeftTouch"
    const val SLIDE_ACCELERATION = "menuSlideAcceleration"
    const val DISTANCE_ACCELERATION = "menuDistanceAcceleration"
    const val SIMULTANEOUS_CONTROL = "menuSimultaneousControl"
    const val GAMEPAD_INPUT_MODE = "menuGamepadInputMode"
    const val SHOW_LOG = "menuShowLog"
    const val AUTO_SHOW_LOG = "menuAutoShowLog"
    const val SHOW_LAUNCH_PROGRESS = "menuShowLaunchProgress"
    const val PERFORMANCE_MODE = "menuPerformanceMode"
    const val ITEM_BAR_WIDTH = "menuItemBarWidth"
    const val ITEM_BAR_HEIGHT = "menuItemBarHeight"
    const val AUTO_FIT = "menuAutoFit"
    const val AUTO_FIT_DIST = "menuAutoFitDist"
    const val SNAP_ADJACENT_ONLY = "menuSnapAdjacentOnly"
    const val SHOW_BOUNDARY = "menuShowBoundary"
    const val HIDE_ALL_VIEWS = "menuHideAllViews"
    const val HIDE_MENU_VIEW = "menuHideMenuView"
    const val AUTO_HIDE_EXTERNAL = "menuAutoHideOnExternal"
    const val CROSS_GROUP_EDIT = "menuCrossGroupEdit"
    const val GAMEPAD_PROMPTED = "menuGamepadPrompted"

    const val MODE_CLICK = 0
    const val MODE_SLIDE = 1
    const val GESTURE_BUILD = 0
    const val GESTURE_FIGHT = 1
    const val PAD_MODE_AUTO = 0
    const val PAD_MODE_MOUSE = 1
    const val PAD_MODE_KEYBOARD = 2

    val KEYS = listOf(
        FORCE_RESOLUTION, FORCE_RESOLUTION_WIDTH, FORCE_RESOLUTION_HEIGHT,
        WINDOW_SCALE, CURSOR_OFFSET, MOUSE_SIZE, MOUSE_OFFSET_X, MOUSE_OFFSET_Y,
        PHYSICAL_MOUSE, MOUSE_MOVE_MODE, CAPTURE_POINTER_KEY, CAPTURE_POINTER_MODIFIER,
        IME_TOGGLE_KEY, IME_TOGGLE_MODIFIER, DISABLE_GESTURE, GESTURE_MODE,
        DISABLE_LEFT_TOUCH, SLIDE_ACCELERATION, DISTANCE_ACCELERATION, SIMULTANEOUS_CONTROL,
        GAMEPAD_INPUT_MODE, SHOW_LOG, AUTO_SHOW_LOG,
        SHOW_LAUNCH_PROGRESS, PERFORMANCE_MODE, ITEM_BAR_WIDTH, ITEM_BAR_HEIGHT,
        AUTO_FIT, AUTO_FIT_DIST, SNAP_ADJACENT_ONLY, SHOW_BOUNDARY, HIDE_ALL_VIEWS,
        HIDE_MENU_VIEW, AUTO_HIDE_EXTERNAL, CROSS_GROUP_EDIT, GAMEPAD_PROMPTED
    )

    private fun sp(context: Context) = context.getSharedPreferences("menu_options", Context.MODE_PRIVATE)

    fun bool(context: Context, key: String, fallback: Boolean = false): Boolean =
        runCatching { sp(context).getBoolean(key, fallback) }.getOrDefault(fallback)

    fun int(context: Context, key: String, fallback: Int = 0): Int =
        runCatching { sp(context).getInt(key, fallback) }.getOrDefault(fallback)

    fun string(context: Context, key: String, fallback: String = ""): String =
        runCatching { sp(context).getString(key, fallback) ?: fallback }.getOrDefault(fallback)

    fun set(context: Context, key: String, value: Any) {
        runCatching {
            val editor = sp(context).edit()
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Float -> editor.putFloat(key, value)
                is String -> editor.putString(key, value)
            }
            editor.commit()
        }
    }

    private val BOOL_KEYS = setOf(
        FORCE_RESOLUTION, PHYSICAL_MOUSE, DISABLE_GESTURE, DISABLE_LEFT_TOUCH,
        SLIDE_ACCELERATION, DISTANCE_ACCELERATION, SIMULTANEOUS_CONTROL,
        SHOW_LOG, AUTO_SHOW_LOG, SHOW_LAUNCH_PROGRESS, PERFORMANCE_MODE,
        AUTO_FIT, SNAP_ADJACENT_ONLY, HIDE_ALL_VIEWS, HIDE_MENU_VIEW,
        AUTO_HIDE_EXTERNAL, CROSS_GROUP_EDIT
    )

    fun defaults(key: String): Any = when (key) {
        FORCE_RESOLUTION_WIDTH -> 1920
        FORCE_RESOLUTION_HEIGHT -> 1080
        WINDOW_SCALE -> 100
        MOUSE_SIZE -> 15
        CAPTURE_POINTER_KEY -> FCLKeycodes.KEY_F8
        IME_TOGGLE_KEY -> FCLKeycodes.KEY_ENTER
        IME_TOGGLE_MODIFIER -> 1
        ITEM_BAR_WIDTH -> 100
        ITEM_BAR_HEIGHT -> 100
        AUTO_FIT, SHOW_LAUNCH_PROGRESS, SHOW_BOUNDARY, AUTO_HIDE_EXTERNAL -> true
        GAMEPAD_PROMPTED -> false
        in BOOL_KEYS -> false
        else -> 0
    }
}
