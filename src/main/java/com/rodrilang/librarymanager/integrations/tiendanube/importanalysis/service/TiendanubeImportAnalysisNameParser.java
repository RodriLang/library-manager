package com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.service;

import com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.enums.TiendanubeImportAnalysisNameFormat;
import com.rodrilang.librarymanager.util.TextNormalizer;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure, shared parser for preview and execution. Never writes catalog data. */
final class TiendanubeImportAnalysisNameParser {
    private TiendanubeImportAnalysisNameParser() {}

    record NameParts(String title, List<String> authorNames, String problem) {}

    // Spaced hyphen, en dash and em dash; hyphens inside titles/surnames are preserved.
    private static final Pattern NAME_SEPARATOR = Pattern.compile("\\s+[-–—]\\s+");

    static NameParts parse(String remoteName, TiendanubeImportAnalysisNameFormat format) {
        if (remoteName == null || remoteName.isBlank()) {
            return new NameParts(null, List.of(), "La publicación no tiene título.");
        }
        String name = remoteName.trim();
        if (format == TiendanubeImportAnalysisNameFormat.TITLE_ONLY) {
            return titleWithoutAuthor(name);
        }

        Matcher separators = NAME_SEPARATOR.matcher(name);
        int start = -1;
        int end = -1;
        while (separators.find()) {
            start = separators.start();
            end = separators.end();
            if (format == TiendanubeImportAnalysisNameFormat.AUTHOR_TITLE
                    || format == TiendanubeImportAnalysisNameFormat.TITLE_BEFORE_SEPARATOR) break;
        }

        // Explicitly discard everything after the FIRST spaced separator. Keep
        // hyphens inside words unchanged; a name without a separator is all title.
        if (format == TiendanubeImportAnalysisNameFormat.TITLE_BEFORE_SEPARATOR) {
            return titleWithoutAuthor(start < 0 ? name : name.substring(0, start).trim());
        }

        boolean optionalAuthor = format == TiendanubeImportAnalysisNameFormat.TITLE_AUTHOR_OPTIONAL;
        if (start < 0) {
            return optionalAuthor ? titleWithoutAuthor(name)
                    : new NameParts(name, List.of(), "No se encontró el separador entre título y autor.");
        }

        String before = name.substring(0, start).trim();
        String after = name.substring(end).trim();
        String title = format == TiendanubeImportAnalysisNameFormat.AUTHOR_TITLE ? after : before;
        String authorText = format == TiendanubeImportAnalysisNameFormat.AUTHOR_TITLE ? before : after;
        List<String> authors = parseAuthors(authorText);
        if (authors.isEmpty()) {
            // In mixed mode keep the ENTIRE name if the suffix cannot reliably
            // be interpreted as an author. It might be a genuine subtitle.
            return optionalAuthor ? titleWithoutAuthor(name)
                    : new NameParts(name, List.of(), "No se pudo identificar un autor claro con el formato elegido. Revisalo manualmente.");
        }
        return validTitle(title, authors);
    }

    private static NameParts titleWithoutAuthor(String title) {
        return validTitle(title, List.of());
    }

    private static NameParts validTitle(String title, List<String> authors) {
        if (title.isBlank() || TextNormalizer.normalizeForSort(title).isBlank()) {
            return new NameParts(title, List.of(), "La publicación no tiene un título válido.");
        }
        if (title.length() > 255) {
            return new NameParts(title, List.of(), "El título supera los 255 caracteres. Revisalo manualmente.");
        }
        return new NameParts(title, authors, null);
    }

    private static List<String> parseAuthors(String suffix) {
        String normalized = TextNormalizer.normalizeForMatch(suffix);
        if (normalized.replace(" ", "").equals("aavv") || normalized.equals("varios autores")) {
            return List.of("AA. VV.");
        }
        // Genre/subtitle/edition labels must not create fictitious authors.
        if (isNonAuthorLabel(normalized)) {
            return List.of();
        }
        List<String> authors = Arrays.stream(suffix.split("\\s*;\\s*", -1))
                .map(String::trim).toList();
        if (authors.size() == 1) {
            String[] pair = suffix.split("\\s+y\\s+");
            // Split an explicit pair of complete names, not surnames like Ortega y Gasset.
            if (pair.length == 2 && Arrays.stream(pair).allMatch(s -> s.trim().split("\\s+").length >= 2)) {
                authors = Arrays.stream(pair).map(String::trim).toList();
            }
        }
        if (authors.stream().anyMatch(s -> !s.matches("[\\p{L}\\p{M} .,·'’\\-]+")
                || s.length() > 255
                || isNonAuthorLabel(TextNormalizer.normalizeForMatch(s))
                || TextNormalizer.normalizeForMatch(s).split("\\s+").length < 2)) {
            return List.of();
        }
        return authors;
    }

    private static boolean isNonAuthorLabel(String normalized) {
        return normalized.isBlank() || normalized.matches(".*\\d.*")
                || normalized.matches("^(antologias?|edicion|editorial|coleccion|tomo|volumen|poesia|poemario|novela|cuento|ensayo|compilacion|narrativa|equipo editorial|sin autor|autor desconocido)( .*)?$");
    }
}
