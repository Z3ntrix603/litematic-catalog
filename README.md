# Litematic Catalog

Client-Addon für Litematica auf Minecraft Java 26.2 und 1.21.11 mit Fabric. Das Hauptmenü von Litematica erhält den Eintrag **Online Schematics**. Die Oberfläche nutzt MaLiLib und dessen Schaltflächen und Hintergrunddarstellung.

## Installation

1. Fabric Loader und die passende Java-Version verwenden. Für 26.2 ist Java 25 erforderlich, für 1.21.11 Java 21.
2. Fabric API, Litematica und MaLiLib für dieselbe Minecraft-Version installieren. Getestete Kombinationen sind Litematica 0.28.9 und MaLiLib 0.29.7 für 26.2 sowie Litematica 0.26.17 und MaLiLib 0.27.21 für 1.21.11.
3. Die passende JAR aus den GitHub Releases in den `mods`-Ordner legen. Für 26.2 heißt sie `litematic-catalog-1.4.0-26.2.jar`, für 1.21.11 `litematic-catalog-1.4.0-1.21.11.jar`. Ältere Katalog-JARs entfernen.
4. Im Spiel das Litematica-Menü öffnen und **Online Schematics** auswählen.

## Nutzung

Das Kachelraster enthält Einträge von TMC Catalogue, TheySix, MineMev, Abfielder, SchemStudio und BuildSchematics. Über das Suchfeld lassen sich Titel und Kategorien durchsuchen. **Categories** öffnet die Kategorien mit passenden Minecraft-Item-Icons. Die Schaltfläche daneben wechselt die Quelle. Mit den Pfeilen oder dem Mausrad blättert man durch die Ergebnisse. Tabs zeigen den Katalog, Favoriten und lokale `.litematic`-Dateien. Version und Sortierung können gefiltert werden.

Eine Kachel öffnet die Detailansicht mit Bild, Version, Raten und Beschreibung, soweit die Quelle diese Angaben liefert. TMCC-Einträge zeigen außerdem verfügbare Angaben zu Schwierigkeit, Eigenschaften und Bauhinweisen. **Download** speichert verfügbare Litematic-Dateien von TMC Catalogue, TheySix, MineMev und Abfielder in Litematicas Schematic-Ordner. **Place now** lädt die Datei und setzt die Platzierung an der Spielerposition. Bei SchemStudio und BuildSchematics führt **Website** zur Quellseite. Dort liegen auch andere Dateiformate und Konvertierungen, für die kein direkter Litematic-Download angeboten wird.

Die Listen werden im Hintergrund geladen und sechs Stunden lokal zwischengespeichert. TMCC-Bilder laden bei Bedarf. Bei TheySix erzeugt die Mod eine Draufsicht aus den Blöcken der verlinkten Litematic-Datei. Diese Vorschaubilder werden bis 200 MB oder 30 Tage zwischengespeichert. Die Darstellung verwendet vereinfachte Farben und ist keine 3D-Ansicht. **Refresh** aktualisiert die Listen. Fehlt eine Datei oder schlägt das Laden fehl, erscheint ein Platzhalter oder eine Fehlermeldung. Die Anbieter können ihre Seitenstruktur oder Downloadbedingungen ändern. Falls ein direkter Download nicht verfügbar ist, kann die verlinkte Seite im Browser geöffnet werden. Vorhandene Dateien werden nicht überschrieben. **Settings** erlaubt das Deaktivieren einzelner Quellen und einen eigenen Download-Ordner. Alle derzeitigen Quellen sind öffentlich; API-Keys werden nicht benötigt.

## Build

Für 26.2 mit JDK 25 im Projektordner `gradlew.bat build` ausführen. Für 1.21.11 mit JDK 21 in `versions/1.21.11` denselben Befehl ausführen. Die JARs liegen im jeweiligen `build/libs`-Ordner. Die Tests laufen ohne Minecraft-Fenster. Der optionale Online-Test lässt sich mit `CATALOG_LIVE_TEST=1` aktivieren.
