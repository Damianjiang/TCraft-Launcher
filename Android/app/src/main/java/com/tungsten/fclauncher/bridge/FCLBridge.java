package com.tungsten.fclauncher.bridge;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;

import org.lwjgl.glfw.CallbackBridge;

import java.io.File;
import java.io.FileOutputStream;

public class FCLBridge {
    public static final int DEFAULT_WIDTH = 1280;
    public static final int DEFAULT_HEIGHT = 720;

    public static boolean FORCE_RESOLUTION = false;
    public static float FORCE_RESOLUTION_SCALE = -1;
    public static int FORCE_RESOLUTION_WIDTH = 1920;
    public static int FORCE_RESOLUTION_HEIGHT = 1080;
    public static int FORCE_RESOLUTION_START_SIZE = -1;

    public static final int CursorEnabled = 1;
    public static final int CursorDisabled = 0;

    private static Context appContext;

    private FCLBridgeCallback callback;
    private double scaleFactor = 1f;
    private String controller = "Default";
    private String gameDir;
    private String logPath;
    private String renderer;
    private String java;
    private Surface surface;
    private boolean surfaceDestroyed;
    private Handler handler;
    private Thread thread;
    private String modSummary;

    static {
        System.loadLibrary("fcl");
        System.loadLibrary("pojavexec_awt");
    }

    public static void init(Context context) {
        appContext = context.getApplicationContext();
    }

    public static Context getAppContext() {
        return appContext;
    }

    public FCLBridge() {
    }

    public static native void nativeClipboardReceived(String data, String mimeTypeSub);

    public native int[] renderAWTScreenFrame();

    public native void nativeSendData(int type, int i1, int i2, int i3, int i4);

    public native void nativeMoveWindow(int x, int y);

    public native int redirectStdio(String path);

    public native int chdir(String path);

    public native void setenv(String key, String value);

    public native long dlopen(String path);

    public native void setLdLibraryPath(String path);

    public native void setupExitTrap(FCLBridge bridge);

    public static native void initializeHooks();

    public static native long getJavaVMPointer();

    public static native String jObjectToString(Object object);

    public void setThread(Thread thread) {
        this.thread = thread;
    }

    public Thread getThread() {
        return thread;
    }

    public FCLBridgeCallback getCallback() {
        return callback;
    }

    public void execute(Surface surface, FCLBridgeCallback callback) {
        this.handler = new Handler(Looper.getMainLooper());
        this.callback = callback;
        this.surface = surface;
        CallbackBridge.setFCLBridge(this);
        receiveLog("==================== Before Start ====================\n");
        receiveLog("invoke redirectStdio\n");
        int errorCode = redirectStdio(getLogPath());
        if (errorCode != 0) {
            receiveLog("Can't exec redirectStdio! Error code: " + errorCode + "\n");
        }
        if (appContext != null) {
            try {
                File dir = new File(appContext.getFilesDir(), "logs");
                dir.mkdirs();
                FileOutputStream out = new FileOutputStream(new File(dir, "launch_selfcheck.log"), true);
                out.write(("redirectStdio: code=" + errorCode + " path=" + getLogPath() + "\n").getBytes("UTF-8"));
                out.close();
            } catch (Exception ignored) {
            }
        }
        if (surface != null) {
            receiveLog("invoke setupBridgeWindow\n");
            CallbackBridge.setupBridgeWindow(surface);
        }
        if (thread != null) {
            thread.start();
        }
    }

    public void pushEventMouseButton(int button, boolean press) {
        CallbackBridge.sendMouseButton(button, press);
    }

    public void pushEventPointer(float x, float y) {
        if (FORCE_RESOLUTION) {
            x = (x - FORCE_RESOLUTION_START_SIZE) / FORCE_RESOLUTION_SCALE;
            y = y / FORCE_RESOLUTION_SCALE;
        } else {
            x *= (float) scaleFactor;
            y *= (float) scaleFactor;
        }
        CallbackBridge.sendCursorPos(x, y);
    }

    public static void pushEventLookDelta(float x, float y) {
        if (FORCE_RESOLUTION) {
            x /= FORCE_RESOLUTION_SCALE;
            y /= FORCE_RESOLUTION_SCALE;
        }
        CallbackBridge.sendCursorDelta(x, y);
    }

    public void pushEventKey(int keyCode, int keyChar, boolean press) {
        CallbackBridge.sendKeycode(keyCode, (char) keyChar, 0, CallbackBridge.getCurrentMods(), press);
    }

    public void pushEventChar(char keyChar) {
        CallbackBridge.sendChar(keyChar);
    }

    public void pushEventWindow(int width, int height) {
        CallbackBridge.sendScreenSize(width, height);
    }

    public void onExit(int code) {
        if (callback != null) {
            callback.onLog("\nOpenJDK exited with code : " + code + "\n");
            callback.onExit(code);
        }
    }

    public void setCursorMode(int mode) {
        if (callback != null) {
            callback.onCursorModeChange(mode);
        }
    }

    public void setPrimaryClipString(String string) {
        if (appContext == null) return;
        ClipboardManager clipboard = (ClipboardManager) appContext.getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("TCraft Clipboard", string));
    }

    public String getPrimaryClipString() {
        if (appContext == null) return null;
        ClipboardManager clipboard = (ClipboardManager) appContext.getSystemService(Context.CLIPBOARD_SERVICE);
        if (!clipboard.hasPrimaryClip() || clipboard.getPrimaryClip() == null) return null;
        ClipData.Item item = clipboard.getPrimaryClip().getItemAt(0);
        CharSequence text = item.getText();
        return text == null ? null : text.toString();
    }

    public static void openLink(final String link) {
        if (appContext == null || link == null) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            Uri uri = link.startsWith("http") ? Uri.parse(link) : Uri.fromFile(new File(link));
            intent.setDataAndType(uri, "*/*");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            appContext.startActivity(Intent.createChooser(intent, "").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Throwable ignored) {
        }
    }

    public static void querySystemClipboard() {
        if (appContext == null) return;
        ClipboardManager clipboard = (ClipboardManager) appContext.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard.getPrimaryClip() == null || clipboard.getPrimaryClip().getItemCount() == 0) {
            nativeClipboardReceived(null, null);
            return;
        }
        CharSequence text = clipboard.getPrimaryClip().getItemAt(0).getText();
        nativeClipboardReceived(text == null ? null : text.toString(), "plain");
    }

    public static void putClipboardData(String data, String mimeType) {
        if (appContext == null) return;
        ClipboardManager clipboard = (ClipboardManager) appContext.getSystemService(Context.CLIPBOARD_SERVICE);
        if ("text/html".equals(mimeType)) {
            clipboard.setPrimaryClip(ClipData.newHtmlText("AWT Paste", data, data));
        } else {
            clipboard.setPrimaryClip(ClipData.newPlainText("AWT Paste", data));
        }
    }

    public void setScaleFactor(double scaleFactor) {
        this.scaleFactor = scaleFactor;
    }

    public double getScaleFactor() {
        return scaleFactor;
    }

    public void setController(String controller) {
        this.controller = controller;
    }

    public String getController() {
        return controller;
    }

    public void setGameDir(String gameDir) {
        this.gameDir = gameDir;
    }

    public String getGameDir() {
        return gameDir;
    }

    public void setRenderer(String renderer) {
        this.renderer = renderer;
    }

    public String getRenderer() {
        return renderer;
    }

    public void setJava(String java) {
        this.java = java;
    }

    public String getJava() {
        return java;
    }

    public void setSurfaceDestroyed(boolean surfaceDestroyed) {
        this.surfaceDestroyed = surfaceDestroyed;
    }

    public boolean isSurfaceDestroyed() {
        return surfaceDestroyed;
    }

    public String getLogPath() {
        return logPath;
    }

    public void setLogPath(String logPath) {
        this.logPath = logPath;
    }

    public void receiveLog(String log) {
        if (callback != null) {
            callback.onLog(log);
        }
    }

    public static int getFps() {
        return CallbackBridge.getFps();
    }

    public String getModSummary() {
        return modSummary;
    }

    public void setModSummary(String modSummary) {
        this.modSummary = modSummary;
    }
}
