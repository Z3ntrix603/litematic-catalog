package de.litematiccatalog.catalog;

import com.google.gson.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import java.net.URI;
import java.util.*;

final class ExternalCatalog {
    private ExternalCatalog() {}

    static List<CatalogEntry> load(String source) throws Exception {
        return switch (source) {
            case "MineMev" -> mineMev();
            case "Abfielder" -> abfielder();
            case "SchemStudio" -> schemStudio();
            case "BuildSchematics" -> buildSchematics();
            default -> List.of();
        };
    }

    private static List<CatalogEntry> mineMev() throws Exception {
        var result = new LinkedHashMap<String, CatalogEntry>();
        int pages = 1;
        for (int page = 1; page <= pages && page <= 1000; page++) {
            JsonObject data = JsonParser.parseString(CatalogService.getText(
                    "https://www.minemev.com/api/v2/search?search=&pagesize=100&page=" + page)).getAsJsonObject();
            pages = data.get("total_pages").getAsInt();
            for (JsonElement element : data.getAsJsonArray("posts")) {
                JsonObject post = element.getAsJsonObject();
                String vendor = value(post, "vendor"), id = value(post, "uuid");
                if (id.isBlank() || vendor.isBlank()) continue;
                String title = value(post, "post_name");
                String tag = first(post, "tags").replace('_', ' ').replace('-', ' ');
                String version = joined(post, "versions");
                String thumbnail = value(post, "thumbnail_url");
                if (thumbnail.isBlank()) thumbnail = first(post, "images");
                String key = vendor + "/" + id;
                result.putIfAbsent(key, new CatalogEntry("MineMev", key, title, tag + " · " + version,
                        "https://www.minemev.com/p/" + key + "/", "",
                        tag.isBlank() ? "Other" : tag, value(post, "description"), thumbnail,
                        version, "", "", joined(post, "tags"),
                        number(post, "downloads"), value(post, "published_at")));
            }
        }
        return List.copyOf(result.values());
    }

    private static List<CatalogEntry> abfielder() throws Exception {
        var result = new LinkedHashMap<String, CatalogEntry>();
        for (int page = 1; page <= 1000; page++) {
            String url = "https://abfielder.com/Products/BrowseProducts.php?page=" + page
                    + "&sort=trending&game=minecraft&productType=1";
            Document doc;
            try { doc = Jsoup.parse(CatalogService.getText(url), url); }
            catch (Exception e) { if (page == 1) throw e; else break; }
            int before = result.size();
            for (Element link : doc.select("a[href*=/Products/ProductDetails.php?id=]")) {
                String id = link.absUrl("href").replaceAll(".*[?&]id=", "").replaceAll("&.*", "");
                if (!id.matches("\\d+")) continue;
                String title = link.select("h5").text();
                if (title.isBlank()) title = link.attr("aria-label").replace("View details for ", "");
                if (title.isBlank()) continue;
                String image = link.select("img").attr("abs:src");
                result.putIfAbsent(id, new CatalogEntry("Abfielder", id, title, "Schematic",
                        link.absUrl("href"), "", "Other", "", image, "", "", "", ""));
            }
            if (result.size() == before) break;
        }
        return List.copyOf(result.values());
    }

    private static List<CatalogEntry> schemStudio() throws Exception {
        var result = new LinkedHashMap<String, CatalogEntry>();
        for (int page = 1; page <= 1000; page++) {
            String url = "https://schemstudio.com/explore/farm" + (page == 1 ? "" : "?page=" + page);
            Document doc;
            try { doc = Jsoup.parse(CatalogService.getText(url), url); }
            catch (Exception e) { if (page == 1) throw e; else break; }
            int before = result.size();
            for (Element link : doc.select("a[href^=/builds/]")) {
                String path = link.attr("href"), id = path.substring("/builds/".length());
                if (!id.matches("[a-z0-9-]+")) continue;
                Element card = link.closest("article");
                if (card == null) card = link.parent();
                String title = card.select("h2,h3").text();
                if (title.isBlank()) title = link.text();
                if (title.isBlank()) title = id.replace('-', ' ');
                Element img = card.selectFirst("img");
                String image = img == null ? "" : img.absUrl("src");
                result.putIfAbsent(id, new CatalogEntry("SchemStudio", id, title, "Farm",
                        "https://schemstudio.com" + path, "", "Farm", "", image,
                        "", "", "", ""));
            }
            if (result.size() == before) break;
        }
        return List.copyOf(result.values());
    }

    private static List<CatalogEntry> buildSchematics() throws Exception {
        var result = new LinkedHashMap<String, CatalogEntry>();
        for (int page = 1; page <= 1000; page++) {
            String url = "https://buildschematics.com/schematics/farms" + (page == 1 ? "" : "/page/" + page);
            Document doc;
            try { doc = Jsoup.parse(CatalogService.getText(url), url); }
            catch (Exception e) { if (page == 1) throw e; else break; }
            int before = result.size();
            for (Element link : doc.select("a[href^=/presets/]")) {
                String path = link.attr("href"), id = path.substring("/presets/".length());
                if (!id.matches("[a-z0-9-]+")) continue;
                Element card = link.closest("article");
                if (card == null) card = link.parent();
                String title = card.select("h2,h3").text();
                if (title.isBlank()) title = link.text();
                if (title.isBlank()) title = id.replace('-', ' ');
                Element img = card.selectFirst("img");
                String image = img == null ? "" : img.absUrl("src");
                result.putIfAbsent(id, new CatalogEntry("BuildSchematics", id, title, "Farm",
                        "https://buildschematics.com" + path, "", "Farm", "", image,
                        "", "", "", ""));
            }
            if (result.size() == before) break;
        }
        return List.copyOf(result.values());
    }

    private static String value(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() || !e.isJsonPrimitive() ? "" : e.getAsString();
    }
    private static String first(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonArray() && !e.getAsJsonArray().isEmpty()
                ? e.getAsJsonArray().get(0).getAsString() : "";
    }
    private static String joined(JsonObject o, String key) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonArray()) return "";
        var parts = new ArrayList<String>();
        for (JsonElement item : e.getAsJsonArray()) if (item.isJsonPrimitive()) parts.add(item.getAsString());
        return String.join(", ", parts);
    }
    private static long number(JsonObject o, String key) {
        try { return o.get(key).getAsLong(); } catch (Exception e) { return 0; }
    }
}
