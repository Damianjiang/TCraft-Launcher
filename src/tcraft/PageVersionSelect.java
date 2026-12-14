package tcraft;

import javafx.scene.Node;

public class PageVersionSelect implements Page {

    private final PageInstance inner;
    private final MainWindow win;

    public PageVersionSelect(MainWindow win) {
        this.win = win;
        this.inner = new PageInstance(win, true);
    }

    @Override
    public double leftWidth() {
        return 300;
    }

    @Override
    public Node left() {
        return PageInstance.buildFolderPanel(win);
    }

    @Override
    public Node right() {
        return inner.right();
    }
}
