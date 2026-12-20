package de.litematiccatalog.catalog;

import java.util.List;

public interface SchematicProvider {
    String name();
    List<CatalogEntry> load() throws Exception;
}
