package tcraft;

import javafx.scene.Node;

public interface Page {
    default Node left() {
        return null;
    }

    default double leftWidth() {
        return 0;
    }

    Node right();

    default String key() {
        return "";
    }

    default String sectionKey() {
        return null;
    }

    // Non-null when a main page hosts a focused sub-view; null means the normal layout.
    default String subViewTitle() {
        return null;
    }

    default boolean handleBack() {
        return false;
    }

    default void onHide() {
    }
}
