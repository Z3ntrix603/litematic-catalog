package de.litematiccatalog.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class PreviewServiceTest {
    @TempDir Path temp;

    @Test
    @EnabledIfEnvironmentVariable(named = "CATALOG_LIVE_TEST", matches = "1")
    void loadsRealPreviewsAndDescriptions() throws Exception {
        var catalog = new CatalogService(temp.resolve("catalog")).load().get();
        var previews = new PreviewService(temp.resolve("previews"));
        var tmc = catalog.entries().stream().filter(e -> e.source().equals("TMC Catalogue") && e.id().equals("65"))
                .findFirst().orElseThrow();
        var image = previews.preview(tmc).get();
        assertTrue(image.png().length > 100, "TMC preview missing");
        assertFalse(previews.details(tmc).get().description().isBlank());
        assertTrue(previews.details(tmc).get().details().contains("Rates:"));
        var six = catalog.entries().stream().filter(e -> e.source().equals("TheySix") && !e.thumbnail().isBlank())
                .findFirst().orElseThrow();
        assertTrue(previews.preview(six).get().png().length > 100, "TheySix preview missing");
        assertFalse(previews.details(six).get().description().isBlank());
    }
}
