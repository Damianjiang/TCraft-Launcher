package tcraft;

import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

// Wraps JavaFX native system file dialogs; backends are Win32 IFileOpenDialog, macOS NSOpenPanel and GTK on Linux.
final class FileDialogs {

    private static File lastDir;

    private FileDialogs() {
    }

    static File choosePng(MainWindow win, String title) throws Exception {
        FileChooser chooser = base(title);
        File file = chooser.showOpenDialog(owner(win));
        if (file != null) rememberDir(file);
        return file;
    }

    static File savePng(MainWindow win, String title, String initialName) throws Exception {
        FileChooser chooser = base(title);
        chooser.setInitialFileName(withPngSuffix(initialName == null || initialName.isBlank()
                ? "skin.png" : initialName));
        File file = chooser.showSaveDialog(owner(win));
        if (file == null) return null;
        rememberDir(file);
        if (file.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".png")) return file;
        return new File(file.getAbsoluteFile().getParentFile(), file.getName() + ".png");
    }

    private static void rememberDir(File file) {
        File parent = file.getAbsoluteFile().getParentFile();
        if (parent != null && parent.isDirectory()) lastDir = parent;
    }

    private static FileChooser base(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(Lang.t(title));
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(Lang.t("PNG 图片"), "*.png"),
                new FileChooser.ExtensionFilter(Lang.t("所有文件"), "*.*"));
        File dir = initialDir();
        if (dir != null) chooser.setInitialDirectory(dir);
        return chooser;
    }

    // JavaFX rejects missing or non-directory initial directories with IllegalArgumentException.
    private static File initialDir() {
        if (lastDir != null && lastDir.isDirectory()) return lastDir;
        String home = System.getProperty("user.home", "");
        if (!home.isEmpty()) {
            Path pictures = Paths.get(home, "Pictures");
            if (Files.isDirectory(pictures)) return pictures.toFile();
            File homeDir = new File(home);
            if (homeDir.isDirectory()) return homeDir;
        }
        return null;
    }

    private static Window owner(MainWindow win) {
        Window w = win == null ? null : win.stage;
        if (w == null || !w.isShowing()) return null;
        if (w instanceof Stage st && st.isIconified()) st.setIconified(false);
        return w;
    }

    private static String withPngSuffix(String name) {
        String clean = name.replace('\\', '/');
        int slash = clean.lastIndexOf('/');
        if (slash >= 0) clean = clean.substring(slash + 1);
        return clean.toLowerCase(java.util.Locale.ROOT).endsWith(".png") ? clean : clean + ".png";
    }
}
