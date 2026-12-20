package de.litematiccatalog.catalog;

import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;

public final class CatalogConfig {
    private static final Gson JSON = new Gson();
    private final Path file;
    private final Set<String> disabled = new HashSet<>();
    private final Set<String> favorites = new HashSet<>();
    private final Map<String, String> downloaded = new HashMap<>();
    private String downloadFolder = "";

    public CatalogConfig(Path file) {
        this.file = file;
        try {
            if (Files.isRegularFile(file)) {
                var saved = JSON.fromJson(Files.readString(file), Data.class);
                if (saved != null) {
                    if (saved.disabled != null) disabled.addAll(saved.disabled);
                    if (saved.favorites != null) favorites.addAll(saved.favorites);
                    if (saved.downloaded != null) downloaded.putAll(saved.downloaded);
                    if (saved.downloadFolder != null) downloadFolder = saved.downloadFolder;
                }
            }
        } catch (Exception ignored) {}
    }

    private record Data(Set<String> disabled, Set<String> favorites,
                        Map<String, String> downloaded, String downloadFolder) {}
    public synchronized boolean enabled(String source) { return !disabled.contains(source); }
    public synchronized void toggleSource(String source) {
        if (!disabled.add(source)) disabled.remove(source);
        save();
    }
    public synchronized boolean favorite(CatalogEntry entry) { return favorites.contains(key(entry)); }
    public synchronized void toggleFavorite(CatalogEntry entry) {
        if (!favorites.add(key(entry))) favorites.remove(key(entry));
        save();
    }
    private static String key(CatalogEntry e) { return e.source() + ":" + e.id(); }
    public synchronized String downloaded(CatalogEntry e) { return downloaded.getOrDefault(key(e), ""); }
    public synchronized void rememberDownload(CatalogEntry e, Path path) {
        downloaded.put(key(e), path.toAbsolutePath().toString());
        save();
    }
    public synchronized String downloadFolder() { return downloadFolder; }
    public synchronized void setDownloadFolder(String path) { downloadFolder = path.strip(); save(); }
    private void save() {
        try {
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(), "settings-", ".tmp");
            Files.writeString(temp, JSON.toJson(new Data(Set.copyOf(disabled), Set.copyOf(favorites),
                    Map.copyOf(downloaded), downloadFolder)));
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ignored) {}
    }
}
