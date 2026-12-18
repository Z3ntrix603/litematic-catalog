package de.litematiccatalog.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.zip.GZIPOutputStream;
import static org.junit.jupiter.api.Assertions.*;

class CatalogServiceTest {
    @TempDir Path temp;

    @Test void parsesTmccCards() throws Exception {
        String html = "<ul data-cards=\"[{&quot;id&quot;:&quot;65&quot;,&quot;search&quot;:&quot;iron farm&quot;,"
                + "&quot;facets&quot;:{&quot;design&quot;:[&quot;Iron&quot;],&quot;version&quot;:[&quot;1.21+&quot;]}}]\">";
        var entries = CatalogService.parseTmcc(html);
        assertEquals(1, entries.size());
        assertEquals("https://tmcc.dev/designs/65/", entries.getFirst().pageUrl());
    }

    @Test void extractsNestedArraysWithEscapes() throws Exception {
        String text = "[{\"title\":\"a ] b\",\"items\":[1,2]}],rest";
        assertEquals("[{\"title\":\"a ] b\",\"items\":[1,2]}]", CatalogService.extractArray(text, 0));
    }

    @Test void rejectsHtmlAndAcceptsCompressedNbt() throws Exception {
        assertThrows(IOException.class, () -> CatalogService.validateLitematic("<html>".getBytes()));
        var bytes = new ByteArrayOutputStream();
        try (var gzip = new GZIPOutputStream(bytes)) { gzip.write(new byte[]{10, 0, 0, 0}); }
        assertDoesNotThrow(() -> CatalogService.validateLitematic(bytes.toByteArray()));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "CATALOG_LIVE_TEST", matches = "1")
    void liveCataloguesAndDownload() throws Exception {
        var service = new CatalogService(temp.resolve("cache"));
        var result = service.load().get();
        assertTrue(result.warnings().isEmpty(), result.warnings().toString());
        assertTrue(result.entries().stream().filter(e -> e.source().equals("TheySix")).count() > 50);
        assertTrue(result.entries().stream().filter(e -> e.source().equals("TMC Catalogue")).count() > 100);
        var entry = result.entries().stream().filter(e -> e.source().equals("TMC Catalogue") && e.id().equals("65"))
                .findFirst().orElseThrow();
        assertTrue(Files.size(service.download(entry, temp.resolve("schematics")).get()) > 0);
        var six = result.entries().stream().filter(e -> e.source().equals("TheySix")
                && e.subtitle().startsWith("Iron") && e.fileUrl().contains("mediafire.com"))
                .findFirst().orElseThrow();
        assertTrue(Files.size(service.download(six, temp.resolve("schematics")).get()) > 0);
    }
}
