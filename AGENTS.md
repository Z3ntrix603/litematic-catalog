# Litematic Catalog
- Fabric client mod for Minecraft 26.2 and 1.21.11.
- Root project builds 26.2 with JDK 25.
- `versions/1.21.11` builds 1.21.11 with JDK 21.
- Build each project with `./gradlew build --console=plain --quiet`.
- `src/main/java/de/litematiccatalog/catalog` contains providers, caching and downloads.
- `gui` contains MaLiLib screens and textures.
- `litematica` contains the load and placement integration.
- Keep shared changes in both version source trees.
