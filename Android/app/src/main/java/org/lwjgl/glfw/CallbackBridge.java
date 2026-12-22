package org.lwjgl.glfw;

import com.tungsten.fclauncher.bridge.FCLBridge;
import com.tungsten.fclauncher.keycodes.FCLKeycodes;
import com.tungsten.fclauncher.keycodes.LwjglKeycodeMap;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

public class CallbackBridge {
    public static final int Button1 = 0;
    public static final int Button2 = 1;
    public static final int Button3 = 2;
    public static final int CLIPBOARD_COPY = 2000;
    public static final int CLIPBOARD_PASTE = 2001;
    public static final int CLIPBOARD_OPEN = 2002;

    public static volatile int windowWidth;
    public static volatile int windowHeight;
    public static volatile int physicalWidth;
    public static volatile int physicalHeight;
    public static volatile float mouseX;
    public static volatile float mouseY;

    public static final ByteBuffer sGamepadButtonBuffer;
    public static final FloatBuffer sGamepadAxisBuffer;
    public static boolean sGamepadDirectInput = false;

    private static volatile boolean isGrabbing;
    private static volatile boolean holdingShift;
    private static volatile boolean holdingCtrl;
    private static volatile boolean holdingAlt;
    private static FCLBridge fclBridge;

    static {
        System.loadLibrary("pojavexec");
        ByteBuffer buttons = null;
        FloatBuffer axes = null;
        try {
            buttons = nativeCreateGamepadButtonBuffer();
            ByteBuffer rawAxes = nativeCreateGamepadAxisBuffer();
            if (rawAxes != null) axes = rawAxes.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
        } catch (Throwable ignored) {
        }
        sGamepadButtonBuffer = buttons != null ? buttons : ByteBuffer.allocateDirect(0);
        sGamepadAxisBuffer = axes != null ? axes : ByteBuffer.allocateDirect(0).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
    }

    public static void setFCLBridge(FCLBridge bridge) {
        fclBridge = bridge;
    }

    public static FCLBridge getFCLBridge() {
        return fclBridge;
    }

    public static boolean isGrabbing() {
        return isGrabbing;
    }

    public static void onGrabStateChanged(boolean grabbing) {
        isGrabbing = grabbing;
        if (fclBridge != null) {
            fclBridge.setCursorMode(grabbing ? FCLBridge.CursorDisabled : FCLBridge.CursorEnabled);
        }
    }

    public static int getCurrentMods() {
        int mods = 0;
        if (holdingShift) mods |= 0x0001;
        if (holdingCtrl) mods |= 0x0002;
        if (holdingAlt) mods |= 0x0004;
        return mods;
    }

    public static void sendCursorPos(float x, float y) {
        mouseX = x;
        mouseY = y;
        nativeSendCursorPos(x, y);
    }

    public static void sendCursorDelta(float x, float y) {
        mouseX += x;
        mouseY += y;
        nativeSendCursorPos(mouseX, mouseY);
    }

    public static void sendKeycode(int keycode, char keychar, int scancode, int modifiers, boolean isDown) {
        if (keycode == FCLKeycodes.KEY_LEFTSHIFT || keycode == FCLKeycodes.KEY_RIGHTSHIFT) holdingShift = isDown;
        if (keycode == FCLKeycodes.KEY_LEFTCTRL || keycode == FCLKeycodes.KEY_RIGHTCTRL) holdingCtrl = isDown;
        if (keycode == FCLKeycodes.KEY_LEFTALT || keycode == FCLKeycodes.KEY_RIGHTALT) holdingAlt = isDown;
        int code = LwjglKeycodeMap.convertKeycode(keycode);
        if (code > 0) {
            nativeSendKey(code, scancode, isDown ? 1 : 0, modifiers);
            if (isDown && keychar != '\u0000' && !Character.isISOControl(keychar)) {
                nativeSendCharMods(keychar, modifiers);
                nativeSendChar(keychar);
            }
        }
    }

    public static boolean sendChar(char codepoint) {
        return nativeSendChar(codepoint);
    }

    public static void sendMouseButton(int button, boolean isDown) {
        nativeSendMouseButton(button, isDown ? 1 : 0, getCurrentMods());
    }

    public static void sendScroll(double xoffset, double yoffset) {
        nativeSendScroll(xoffset, yoffset);
    }

    public static void sendScreenSize(int width, int height) {
        windowWidth = width;
        windowHeight = height;
        nativeSendScreenSize(width, height);
    }

    public static void sendUpdateWindowSize(int width, int height) {
        sendScreenSize(width, height);
    }

    public static void resetInputState() {
        holdingShift = false;
        holdingCtrl = false;
        holdingAlt = false;
        nativeResetInputState();
    }

    public static String accessAndroidClipboard(int type, String copy) {
        android.content.Context context = FCLBridge.getAppContext();
        if (context == null) return null;
        android.content.ClipboardManager clipboard =
                (android.content.ClipboardManager) context.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        if (clipboard == null) return null;
        if (type == CLIPBOARD_COPY) {
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("TCraft", copy == null ? "" : copy));
            return null;
        }
        if (type == CLIPBOARD_PASTE) {
            if (!clipboard.hasPrimaryClip() || clipboard.getPrimaryClip() == null
                    || clipboard.getPrimaryClip().getItemCount() == 0) return "";
            CharSequence text = clipboard.getPrimaryClip().getItemAt(0).getText();
            return text == null ? "" : text.toString();
        }
        if (type == CLIPBOARD_OPEN) {
            FCLBridge.openLink(copy);
        }
        return null;
    }

    public static void onDirectInputEnable() {
        sGamepadDirectInput = true;
    }

    public static boolean notifyLauncher(int type, int... action) {
        return false;
    }

    @SuppressWarnings("unused")
    public static void nativeNotifyLauncher(int type, int... action) {
        notifyLauncher(type, action);
    }

    public static native void nativeSetUseInputStackQueue(boolean useInputStackQueue);

    private static native boolean nativeSendChar(char codepoint);

    private static native boolean nativeSendCharMods(char codepoint, int mods);

    private static native void nativeSendKey(int key, int scancode, int action, int mods);

    private static native void nativeSendCursorPos(float x, float y);

    private static native void nativeSendMouseButton(int button, int action, int mods);

    private static native void nativeResetInputState();

    private static native void nativeSendScroll(double xoffset, double yoffset);

    private static native void nativeSendScreenSize(int width, int height);

    public static native void nativeSetWindowAttrib(int attrib, int value);

    public static native void setupBridgeWindow(Object surface);

    public static native void nativeSetGrabbing(boolean grab);

    public static native int getFps();

    private static native ByteBuffer nativeCreateGamepadButtonBuffer();

    private static native ByteBuffer nativeCreateGamepadAxisBuffer();
}
