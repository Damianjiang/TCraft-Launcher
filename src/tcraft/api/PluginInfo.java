package tcraft.api;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// Read-only info from plugin.json under the TCraft Plugin Standard.
public final class PluginInfo {

    public final String id;
    public final String name;
    public final String version;
    public final String author;
    public final String description;
    public final String icon;
    public final String main;
    public final String website;
    public final String standard;
    public final Path dir;
    // declared permissions from plugin.json
    public final List<String> permissions;
    // true for declarative portable packages rendered natively
    public final boolean portable;

    public PluginInfo(String id, String name, String version, String author,
                      String description, String icon, String main, String website,
                      String standard, Path dir, List<String> permissions, boolean portable) {
        this.id = id;
        this.name = name;
        this.version = version;
        this.author = author;
        this.description = description;
        this.icon = icon;
        this.main = main;
        this.website = website;
        this.standard = standard == null || standard.isBlank() ? Protocol.VERSION : standard;
        this.dir = dir;
        this.permissions = permissions == null
                ? Collections.unmodifiableList(new ArrayList<>())
                : Collections.unmodifiableList(new ArrayList<>(permissions));
        this.portable = portable;
    }
}
