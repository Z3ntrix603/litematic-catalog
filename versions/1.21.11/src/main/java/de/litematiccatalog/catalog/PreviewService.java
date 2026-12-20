package de.litematiccatalog.catalog;

import com.google.gson.Gson;
import com.twelvemonkeys.imageio.plugins.webp.WebPImageReaderSpi;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.*;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

public final class PreviewService {
    public record Info(String title, String description, String image, String page, String details) {
        public Info(String title, String description, String image, String page) {
            this(title, description, image, page, "");
        }
    }
    public record Preview(Info info, byte[] png) {}

    private static final ExecutorService NETWORK = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "Litematic Catalog previews");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService DETAILS = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Litematic Catalog details");
        t.setDaemon(true);
        return t;
    });
    private static final Pattern DETAIL = Pattern.compile(
            "(?ms)^## (https://tmcc\\.dev/designs/([a-z0-9]+)/[^\\s]+).*?^description: (.*?)$.*?^title: (.*?)$.*?^image: (.*?)$");
    private static final Pattern CARD = Pattern.compile(
            "(?s)\\* !\\[(.*?) design preview\\]\\((https://[^)]+)\\).*?\\]\\((https://tmcc\\.dev/designs/([a-z0-9]+)/[^)]+)\\)");
    private static final Gson JSON = new Gson();
    private final Path directory;
    private final ConcurrentMap<String, Info> known = new ConcurrentHashMap<>();
    private final AtomicBoolean cleaned = new AtomicBoolean();

    public PreviewService(Path directory) { this.directory = directory; }

    public CompletableFuture<Preview> preview(CatalogEntry entry) {
        return CompletableFuture.supplyAsync(() -> {
            if (cleaned.compareAndSet(false, true)) cleanCache();
            Info info = info(entry, false);
            byte[] image = new byte[0];
            if (entry.source().equals("TheySix")) {
                try {
                    Path schematic = directory.resolve("six-" + entry.id() + "-schematic.png");
                    if (Files.isRegularFile(schematic)) image = Files.readAllBytes(schematic);
                    else {
                        image = SchematicPreview.render(CatalogService.fetchSchematic(entry));
                        Files.createDirectories(directory);
                        Files.write(schematic, image);
                    }
                } catch (Exception ignored) {}
            } else if (!info.image().isBlank()) {
                try { image = image(entry, info.image()); } catch (Exception ignored) {}
            }
            return new Preview(info, image);
        }, NETWORK);
    }

    private void cleanCache() {
        try {
            if (!Files.isDirectory(directory)) return;
            var files = new ArrayList<Path>();
            try (var stream = Files.list(directory)) { stream.filter(Files::isRegularFile).forEach(files::add); }
            files.sort(Comparator.comparingLong((Path p) -> {
                try { return Files.getLastModifiedTime(p).toMillis(); } catch (IOException e) { return 0L; }
            }).reversed());
            long total = 0;
            long oldest = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30);
            for (Path file : files) {
                long size = Files.size(file);
                if (Files.getLastModifiedTime(file).toMillis() < oldest || total + size > 200L * 1024 * 1024)
                    Files.deleteIfExists(file);
                else total += size;
            }
        } catch (IOException ignored) {}
    }

    public CompletableFuture<Info> details(CatalogEntry entry) {
        return CompletableFuture.supplyAsync(() -> info(entry, true), DETAILS);
    }

    private Info info(CatalogEntry e, boolean detailed) {
        if (!e.source().equals("TMC Catalogue"))
            return new Info(e.title(), e.description(), e.thumbnail(), e.pageUrl(), "");
        Info found = known.get(e.id());
        if (found == null) {
            try {
                Path file = directory.resolve("tmc-" + e.id() + ".json");
                if (Files.isRegularFile(file)) {
                    found = JSON.fromJson(Files.readString(file), Info.class);
                    if (found != null) known.put(e.id(), found);
                }
            } catch (Exception ignored) {}
        }
        if (found == null) {
            String[] words = e.title().split("\\s+");
            for (int length : new int[]{6, 3}) {
                String query = String.join(" ", Arrays.copyOf(words, Math.min(length, words.length)));
                try {
                    String response = CatalogService.getText("https://tmcc.dev/.well-known/search?q="
                            + URLEncoder.encode(query, StandardCharsets.UTF_8));
                    parseSearch(response);
                    found = known.get(e.id());
                    if (found != null) break;
                } catch (Exception ignored) {}
                if (words.length <= length) break;
            }
        }
        // Search is the primary source. A visible result absent from search can
        // still use the public preview metadata on its own page.
        if (found == null || (detailed && found.description().isBlank())) {
            try {
                String page = found == null ? e.pageUrl() : found.page();
                String html = CatalogService.getText(page);
                String title = meta(html, "og:title").replace(" - TMC Catalogue", "");
                String desc = meta(html, "og:description");
                String image = meta(html, "og:image");
                if (found != null) {
                    if (title.isBlank()) title = found.title();
                    if (image.isBlank()) image = found.image();
                }
                found = new Info(title.isBlank() ? e.title() : title, desc, image, page);
                remember(e.id(), found);
            } catch (Exception ignored) {}
        }
        if (detailed) {
            try {
                String[] words = e.title().split("\\s+");
                String query = String.join(" ", Arrays.copyOf(words, Math.min(7, words.length)));
                String response = CatalogService.getText("https://tmcc.dev/.well-known/search?q="
                        + URLEncoder.encode(query, StandardCharsets.UTF_8));
                String details = extractDetails(response, e.id());
                if (!details.isBlank()) {
                    if (found == null) found = new Info(e.title(), e.description(), "", e.pageUrl());
                    found = new Info(found.title(), found.description(), found.image(), found.page(), details);
                }
            } catch (Exception ignored) {}
        }
        return found == null ? new Info(e.title(), e.description(), "", e.pageUrl()) : found;
    }

    static String extractDetails(String markdown, String id) {
        Matcher result = Pattern.compile("(?m)^## https://tmcc\\.dev/designs/" + Pattern.quote(id)
                + "/[^\\r\\n]*").matcher(markdown);
        if (!result.find()) return "";
        int next = markdown.indexOf("\n## https://tmcc.dev/designs/", result.end());
        String part = markdown.substring(result.end(), next < 0 ? markdown.length() : next);
        StringBuilder out = new StringBuilder();
        Matcher sections = Pattern.compile("(?m)^## (Rates|Positives|Negatives|Instructions|Notes|Build|Usage|Design Specifications|Lag Info)\\s*$").matcher(part);
        while (sections.find()) {
            String heading = sections.group(1);
            int start = sections.end();
            int stop = part.indexOf("\n## ", start);
            if (stop < 0) stop = part.length();
            String body = part.substring(start, stop);
            StringBuilder plain = new StringBuilder();
            for (String line : body.split("\\R")) {
                line = line.replaceAll("!\\[[^]]*]\\([^)]*\\)", "")
                        .replaceAll("\\[([^]]*)]\\([^)]*\\)", "$1")
                        .replaceAll("[*#`]", "").strip();
                if (line.isBlank() || line.equals("Info") || line.equals("Gallery")) continue;
                if (line.length() > 220) line = line.substring(0, 220);
                if (!plain.isEmpty()) plain.append("  ");
                plain.append(line);
                if (plain.length() > 500) break;
            }
            if (!plain.isEmpty()) out.append(heading).append(": ").append(plain).append("\n");
        }
        return out.toString().strip();
    }

    private void parseSearch(String response) {
        Matcher detail = DETAIL.matcher(response);
        while (detail.find()) remember(detail.group(2), new Info(detail.group(4).replace(" - TMC Catalogue", ""),
                detail.group(3), detail.group(5), detail.group(1)));
        Matcher card = CARD.matcher(response);
        while (card.find()) {
            String id = card.group(4);
            if (!known.containsKey(id)) remember(id, new Info(card.group(1).replace("\\(", "(").replace("\\)", ")"),
                    "", card.group(2), card.group(3)));
        }
    }

    private void remember(String id, Info value) {
        known.put(id, value);
        try {
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("tmc-" + id + ".json"), JSON.toJson(value));
        } catch (IOException ignored) {}
    }

    static String meta(String html, String property) {
        Matcher tags = Pattern.compile("<meta\\b[^>]*>", Pattern.CASE_INSENSITIVE).matcher(html);
        while (tags.find()) {
            String tag = tags.group();
            if (tag.contains("\"" + property + "\"") || tag.contains("'" + property + "'")) {
                Matcher content = Pattern.compile("content=[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE).matcher(tag);
                if (content.find()) return CatalogService.unescape(content.group(1));
            }
        }
        return "";
    }

    private byte[] image(CatalogEntry entry, String url) throws Exception {
        Path file = directory.resolve(entry.source().equals("TheySix") ? "six-" + entry.id() + ".png" : "tmc-" + entry.id() + ".png");
        if (Files.isRegularFile(file)) return Files.readAllBytes(file);
        byte[] bytes = CatalogService.getBytes(url, 6 * 1024 * 1024);
        BufferedImage decoded;
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            ImageReader reader;
            if (bytes.length > 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F') {
                reader = new WebPImageReaderSpi().createReaderInstance();
            } else {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) throw new IOException("Unknown image format");
                reader = readers.next();
            }
            try {
                reader.setInput(input);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 20_000_000L)
                    throw new IOException("Image too large");
                decoded = reader.read(0);
            } finally { reader.dispose(); }
        }
        double scale = Math.min(1, 512.0 / Math.max(decoded.getWidth(), decoded.getHeight()));
        int w = Math.max(1, (int) (decoded.getWidth() * scale)), h = Math.max(1, (int) (decoded.getHeight() * scale));
        var result = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = result.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(decoded, 0, 0, w, h, null);
        } finally { g.dispose(); }
        var out = new ByteArrayOutputStream();
        ImageIO.write(result, "png", out);
        try { Files.createDirectories(directory); Files.write(file, out.toByteArray()); } catch (IOException ignored) {}
        return out.toByteArray();
    }
}
