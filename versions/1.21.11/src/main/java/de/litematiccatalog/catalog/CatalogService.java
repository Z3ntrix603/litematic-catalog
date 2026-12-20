package de.litematiccatalog.catalog;

import com.google.gson.*;
import java.io.*;
import java.net.URI;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import java.util.zip.GZIPInputStream;

public final class CatalogService {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL)
            .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)).build();
    private static final ExecutorService WORKERS = Executors.newVirtualThreadPerTaskExecutor();
    private static final Gson JSON = new Gson();
    private static final Pattern CARDS = Pattern.compile("data-cards=\"([^\"]+)\"");
    private static final Pattern FLIGHT = Pattern.compile("<script>self\\.__next_f\\.push\\((.*?)\\)</script>", Pattern.DOTALL);
    private static final Pattern HREF = Pattern.compile("href=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern MEDIA_BUTTON = Pattern.compile("<a[^>]*href=[\"']([^\"']+)[\"'][^>]*id=[\"']downloadButton[\"']", Pattern.CASE_INSENSITIVE);
    private static final int TEXT_LIMIT = 12 * 1024 * 1024;
    private static final int FILE_LIMIT = 128 * 1024 * 1024;
    private static final Duration CACHE_TTL = Duration.ofHours(6);
    private final Path cache;
    private final CatalogConfig config;

    public CatalogService(Path cache) { this(cache, new CatalogConfig(cache.resolve("settings.json"))); }
    public CatalogService(Path cache, CatalogConfig config) { this.cache = cache; this.config = config; }

    public record Result(List<CatalogEntry> entries, List<String> warnings) {}

    public CompletableFuture<Result> load() {
        var providers = List.<SchematicProvider>of(
                provider("TMC Catalogue", () -> parseTmcc(getText("https://tmcc.dev/designs/"))),
                provider("TheySix", () -> parseTheySix(getText("https://theysix.tech/"))),
                provider("MineMev", () -> ExternalCatalog.load("MineMev")),
                provider("Abfielder", () -> ExternalCatalog.load("Abfielder")),
                provider("SchemStudio", () -> ExternalCatalog.load("SchemStudio")),
                provider("BuildSchematics", () -> ExternalCatalog.load("BuildSchematics")));
        var tasks = providers.stream().filter(p -> config.enabled(p.name()))
                .map(p -> CompletableFuture.supplyAsync(() -> loadSource(p), WORKERS)).toList();
        return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new)).thenApply(unused -> {
            var entries = new ArrayList<CatalogEntry>();
            var warnings = new ArrayList<String>();
            for (var task : tasks) {
                var result = task.join();
                entries.addAll(result.entries()); warnings.addAll(result.warnings());
            }
            return new Result(List.copyOf(entries), List.copyOf(warnings));
        });
    }

    private static SchematicProvider provider(String name, Loader loader) {
        return new SchematicProvider() {
            public String name() { return name; }
            public List<CatalogEntry> load() throws Exception { return loader.load(); }
        };
    }
    private interface Loader { List<CatalogEntry> load() throws Exception; }

    private Result loadSource(SchematicProvider provider) {
        String source = provider.name();
        Path file = cache.resolve(source.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "") + ".json");
        try {
            if (Files.isRegularFile(file) && Files.getLastModifiedTime(file).toInstant()
                    .isAfter(Instant.now().minus(CACHE_TTL))) {
                CatalogEntry[] saved = JSON.fromJson(Files.readString(file), CatalogEntry[].class);
                if (saved != null && saved.length > 0) return new Result(List.of(saved), List.of());
            }
            List<CatalogEntry> entries = provider.load();
            if (entries.isEmpty()) throw new IOException("Catalogue format changed or empty");
            Files.createDirectories(cache);
            Files.writeString(file, JSON.toJson(entries));
            if (Files.size(file) > 8L * 1024 * 1024) Files.deleteIfExists(file);
            return new Result(entries, List.of());
        } catch (Exception e) {
            try {
                CatalogEntry[] saved = JSON.fromJson(Files.readString(file), CatalogEntry[].class);
                if (saved != null && saved.length > 0)
                    return new Result(List.of(saved), List.of(source + ": cached catalogue"));
            } catch (Exception ignored) {}
            return new Result(List.of(), List.of(source + ": unavailable (" + shortError(e) + ")"));
        }
    }

    public void invalidateCache() {
        for (String source : List.of("TMC Catalogue", "TheySix", "MineMev", "Abfielder", "SchemStudio", "BuildSchematics")) {
            try { Files.deleteIfExists(cache.resolve(source.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "") + ".json")); }
            catch (IOException ignored) {}
        }
    }

    public static List<CatalogEntry> parseTmcc(String html) throws IOException {
        Matcher m = CARDS.matcher(html);
        if (!m.find()) throw new IOException("Missing catalogue data");
        JsonArray cards = JsonParser.parseString(unescape(m.group(1))).getAsJsonArray();
        var out = new ArrayList<CatalogEntry>();
        for (JsonElement el : cards) {
            JsonObject obj = el.getAsJsonObject();
            String id = string(obj, "id"), title = string(obj, "search");
            if (!id.matches("[a-z0-9]+") || title.isBlank()) continue;
            JsonObject facets = obj.has("facets") ? obj.getAsJsonObject("facets") : new JsonObject();
            String subtitle = arrayText(facets, "design") + " · " + arrayText(facets, "version");
            title = Character.toUpperCase(title.charAt(0)) + title.substring(1);
            out.add(new CatalogEntry("TMC Catalogue", id, title, subtitle,
                    "https://tmcc.dev/designs/" + id + "/", "",
                    firstArrayText(facets, "design"), "", "",
                    arrayText(facets, "version"), arrayText(facets, "rate"),
                    arrayText(facets, "difficulty"), arrayText(facets, "tag")));
        }
        return out;
    }

    public static List<CatalogEntry> parseTheySix(String html) throws IOException {
        StringBuilder flight = new StringBuilder();
        Matcher m = FLIGHT.matcher(html);
        while (m.find()) {
            JsonArray chunk = JsonParser.parseString(m.group(1)).getAsJsonArray();
            if (chunk.size() > 1 && chunk.get(1).isJsonPrimitive()) flight.append(chunk.get(1).getAsString());
        }
        String marker = "\"initialFarms\":";
        int start = flight.indexOf(marker);
        if (start < 0) throw new IOException("Missing farm data");
        String json = extractArray(flight.toString(), start + marker.length());
        var out = new ArrayList<CatalogEntry>();
        for (JsonElement el : JsonParser.parseString(json).getAsJsonArray()) {
            JsonObject farm = el.getAsJsonObject();
            String id = string(farm, "id"), title = string(farm, "title");
            String file = string(farm, "schematicUrl");
            if (file.isBlank() || !file.toLowerCase(Locale.ROOT).contains(".litematic")) continue;
            if (title.isBlank() || !id.matches("[0-9]+")) continue;
            out.add(new CatalogEntry("TheySix", id, title,
                    string(farm, "farmType") + " · " + string(farm, "version"),
                    "https://theysix.tech/#farms", file, string(farm, "farmType"),
                    (string(farm, "description") + "\n\n" + string(farm, "detailedDescription")).strip(),
                    string(farm, "resolvedThumbnail"), string(farm, "version"),
                    string(farm, "rates"), "", arrayText(farm, "tags"),
                    longValue(farm, "views"),
                    string(farm, "date")));
        }
        return out;
    }

    static String extractArray(String text, int start) throws IOException {
        while (start < text.length() && Character.isWhitespace(text.charAt(start))) start++;
        if (start == text.length() || text.charAt(start) != '[') throw new IOException("Expected array");
        int depth = 0; boolean quoted = false, escaped = false;
        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == '"') quoted = false;
            } else if (c == '"') quoted = true;
            else if (c == '[') depth++;
            else if (c == ']' && --depth == 0) return text.substring(start, i + 1);
        }
        throw new IOException("Incomplete array");
    }

    public CompletableFuture<Path> download(CatalogEntry entry, Path directory) {
        return CompletableFuture.supplyAsync(() -> {
            try { return downloadFile(entry, directory); }
            catch (Exception e) { throw new CompletionException(e); }
        }, WORKERS);
    }

    private Path downloadFile(CatalogEntry entry, Path directory) throws Exception {
        Files.createDirectories(directory);
        String name = entry.title().replaceAll("[^\\p{L}\\p{N} ._-]", "_").strip();
        if (name.length() > 100) name = name.substring(0, 100);
        name = name.replaceAll("[. ]+$", "");
        if (name.isBlank()) name = "schematic";
        String prefix = entry.source().replaceAll("[^A-Za-z0-9]", "");
        String id = entry.id().replaceAll("[^A-Za-z0-9_-]", "_");
        Path target = directory.resolve(prefix + "_" + id + "_" + name + ".litematic");
        if (Files.exists(target)) return target;
        byte[] bytes = fetchSchematic(entry);
        Path temp = Files.createTempFile(directory, ".catalog-", ".part");
        try {
            Files.write(temp, bytes);
            Files.move(temp, target);
        } finally { Files.deleteIfExists(temp); }
        return target;
    }

    static byte[] fetchSchematic(CatalogEntry entry) throws Exception {
        String url = entry.fileUrl();
        if (entry.source().equals("MineMev")) {
            String[] parts = entry.id().split("/", 2);
            JsonArray files = JsonParser.parseString(getText(
                    "https://www.minemev.com/api/v2/files/" + parts[0] + "/" + parts[1] + "/")).getAsJsonArray();
            for (JsonElement element : files) {
                JsonObject f = element.getAsJsonObject();
                if ("litematic".equalsIgnoreCase(string(f, "file_type"))) {
                    url = string(f, "file"); break;
                }
            }
        }
        if (entry.source().equals("Abfielder")) {
            Matcher links = HREF.matcher(getText(entry.pageUrl()));
            while (links.find()) {
                String link = unescape(links.group(1));
                if (link.contains("ProductDownloadThankYou.php") && !link.contains("convert=")) {
                    String page = getText(URI.create(entry.pageUrl()).resolve(link).toString());
                    var download = org.jsoup.Jsoup.parse(page).selectFirst("a#fallbackLink");
                    if (download != null && download.attr("download").toLowerCase(Locale.ROOT).endsWith(".litematic")) {
                        url = URI.create("https://abfielder.com").resolve(download.attr("href")).toString();
                        break;
                    }
                }
            }
        }
        if (url.isBlank() && entry.source().equals("TMC Catalogue")) {
            String page = getText(entry.pageUrl());
            Matcher links = HREF.matcher(page);
            while (links.find()) {
                String link = unescape(links.group(1));
                if (link.toLowerCase(Locale.ROOT).contains(".litematic") && link.startsWith("https://")) {
                    url = link; break;
                }
            }
        }
        if (url.isBlank()) throw new IOException("No .litematic download on this page");
        URI uri = URI.create(url);
        if (uri.getHost() != null && (uri.getHost().equalsIgnoreCase("mediafire.com")
                || uri.getHost().equalsIgnoreCase("www.mediafire.com"))) {
            Matcher button = MEDIA_BUTTON.matcher(getText(url));
            if (!button.find()) throw new IOException("MediaFire requires opening the download page");
            url = unescape(button.group(1));
        }
        byte[] bytes = getBytes(url, FILE_LIMIT);
        validateLitematic(bytes);
        return bytes;
    }

    static void validateLitematic(byte[] bytes) throws IOException {
        if (bytes.length < 3 || (bytes[0] & 255) != 0x1f || (bytes[1] & 255) != 0x8b)
            throw new IOException("Download is not a compressed NBT file");
        try (var gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            if (gzip.read() != 10) throw new IOException("Download is not an NBT compound");
            byte[] buf = new byte[8192]; long total = 0; int n;
            while ((n = gzip.read(buf)) != -1) {
                total += n;
                if (total > 256L * 1024 * 1024) throw new IOException("Uncompressed file is too large");
            }
        }
    }

    static String getText(String url) throws Exception {
        return new String(getBytes(url, TEXT_LIMIT), StandardCharsets.UTF_8);
    }
    static byte[] getBytes(String url, int limit) throws Exception {
        URI uri = URI.create(url);
        if (!"https".equalsIgnoreCase(uri.getScheme())) throw new IOException("HTTPS required");
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60))
                .header("User-Agent", "LitematicCatalog/1.0 Minecraft mod").GET().build();
        var response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            if (response.statusCode() == 401 || response.statusCode() == 403)
                throw new IOException("Access denied by " + uri.getHost());
            if (response.statusCode() == 429)
                throw new IOException("Rate limit reached at " + uri.getHost() + ". Try again later.");
            if (response.statusCode() != 200)
                throw new IOException(uri.getHost() + " returned HTTP " + response.statusCode());
            byte[] bytes = in.readNBytes(limit + 1);
            if (bytes.length > limit) throw new IOException("Response too large");
            return bytes;
        }
    }
    static String unescape(String s) {
        return s.replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }
    private static String string(JsonObject o, String key) {
        JsonElement v = o.get(key);
        return v == null || v.isJsonNull() || !v.isJsonPrimitive() ? "" : v.getAsString();
    }
    private static long longValue(JsonObject o, String key) {
        try { return o.get(key).getAsLong(); } catch (Exception e) { return 0; }
    }
    private static String arrayText(JsonObject o, String key) {
        JsonElement v = o.get(key);
        if (v == null || !v.isJsonArray()) return "";
        var parts = new ArrayList<String>();
        for (JsonElement e : v.getAsJsonArray()) if (e.isJsonPrimitive()) parts.add(e.getAsString());
        return String.join(", ", parts);
    }
    private static String firstArrayText(JsonObject o, String key) {
        JsonElement v = o.get(key);
        return v != null && v.isJsonArray() && !v.getAsJsonArray().isEmpty()
                ? v.getAsJsonArray().get(0).getAsString() : "Other";
    }
    public static String shortError(Throwable e) {
        while (e.getCause() != null) e = e.getCause();
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
