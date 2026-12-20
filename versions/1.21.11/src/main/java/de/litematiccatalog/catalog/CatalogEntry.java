package de.litematiccatalog.catalog;

public record CatalogEntry(String source, String id, String title, String subtitle,
                           String pageUrl, String fileUrl, String category,
                           String description, String thumbnail, String version,
                           String rates, String difficulty, String tags,
                           long downloads, String published) {
    public CatalogEntry {
        category = category == null || category.isBlank() ? "Other" : category;
        description = description == null ? "" : description;
        thumbnail = thumbnail == null ? "" : thumbnail;
        version = version == null ? "" : version;
        rates = rates == null ? "" : rates;
        difficulty = difficulty == null ? "" : difficulty;
        tags = tags == null ? "" : tags;
        published = published == null ? "" : published;
    }
    public CatalogEntry(String source, String id, String title, String subtitle,
                        String pageUrl, String fileUrl, String category,
                        String description, String thumbnail, String version,
                        String rates, String difficulty, String tags) {
        this(source, id, title, subtitle, pageUrl, fileUrl, category,
                description, thumbnail, version, rates, difficulty, tags, 0, "");
    }
    public CatalogEntry(String source, String id, String title, String subtitle,
                        String pageUrl, String fileUrl) {
        this(source, id, title, subtitle, pageUrl, fileUrl,
                subtitle.split(" · ", 2)[0], "", "", "", "", "", "", 0, "");
    }
    public String searchText() {
        return (title + " " + subtitle + " " + category + " " + description + " " + source)
                .toLowerCase(java.util.Locale.ROOT);
    }
}
