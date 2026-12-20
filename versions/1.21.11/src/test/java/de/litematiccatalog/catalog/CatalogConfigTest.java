package de.litematiccatalog.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class CatalogConfigTest {
    @TempDir Path temp;
    @Test void savesSourcesFavoritesAndDownloads() {
        Path file = temp.resolve("settings.json");
        var entry = new CatalogEntry("MineMev", "one", "Test", "", "", "");
        var config = new CatalogConfig(file);
        config.toggleSource("MineMev");
        config.toggleFavorite(entry);
        config.rememberDownload(entry, temp.resolve("test.litematic"));
        config.setDownloadFolder(temp.toString());
        var restored = new CatalogConfig(file);
        assertFalse(restored.enabled("MineMev"));
        assertTrue(restored.favorite(entry));
        assertTrue(restored.downloaded(entry).endsWith("test.litematic"));
        assertEquals(temp.toString(), restored.downloadFolder());
    }
}
