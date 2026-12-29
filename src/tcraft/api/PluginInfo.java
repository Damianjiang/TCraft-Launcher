package tcraft.api;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// Read-only info from plugin.json.
public final class PluginInfo {

    public final String id;
    public final String name;
    public final String version;
    public final String author;
    public final String description;
    public final String icon;
    public final String main;
    public final String website;
    public final int api;
    public final Path dir;
    // declared permissions for portable (api 2) plugins; empty for desktop plugins
    public final List<String> permissions;
    // true when api == 2: declarative portable package rendered natively
    public final boolean portable;

    public PluginInfo(String id, String name, String version, String author,
                      String description, String icon, String main, String website,
                      int api, Path dir) {
        this(id, name, version, author, description, icon, main, website, api, dir, null);
    }

    public PluginInfo(String id, String name, String version, String author,
                      String description, String icon, String main, String website,
                      int api, Path dir, List<String> permissions) {
        this.id = id;
        this.name = name;
        this.version = version;
        this.author = author;
        this.description = description;
        this.icon = icon;
        this.main = main;
        this.website = website;
        this.api = api;
        this.dir = dir;
        this.permissions = permissions == null
                ? Collections.unmodifiableList(new ArrayList<>())
                : Collections.unmodifiableList(new ArrayList<>(permissions));
        this.portable = api == 2;
    }
}
