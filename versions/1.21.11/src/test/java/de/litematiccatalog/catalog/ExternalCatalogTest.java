package de.litematiccatalog.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class ExternalCatalogTest {
    @TempDir Path temp;
    @Test
    @EnabledIfEnvironmentVariable(named = "CATALOG_LIVE_TEST", matches = "1")
    void allSourcesReturnEntries() throws Exception {
        for (String source : new String[]{"MineMev", "Abfielder", "SchemStudio", "BuildSchematics"}) {
            var entries = ExternalCatalog.load(source);
            assertFalse(entries.isEmpty(), source + " returned no entries");
            assertTrue(entries.stream().allMatch(e -> e.pageUrl().startsWith("https://")), source);
            assertFalse(entries.getFirst().title().isBlank(), source + " has an empty title");
            assertFalse(entries.getFirst().thumbnail().isBlank(), source + " has no preview");
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "CATALOG_LIVE_TEST", matches = "1")
    void abfielderDownloadUsesItsSession() throws Exception {
        var entry = new CatalogEntry("Abfielder", "8790", "Raid Farm", "",
                "https://abfielder.com/Products/ProductDetails.php?id=8790", "",
                "Raid", "", "", "1.21.11", "", "", "");
        assertTrue(Files.size(new CatalogService(temp).download(entry, temp.resolve("schematics")).get()) > 0);
    }
}
