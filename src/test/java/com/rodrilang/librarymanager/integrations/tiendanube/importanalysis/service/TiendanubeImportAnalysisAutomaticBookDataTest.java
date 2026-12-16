package com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.service;

import com.rodrilang.librarymanager.exception.BusinessException;
import com.rodrilang.librarymanager.integrations.tiendanube.dto.response.TiendanubeImageResponse;
import com.rodrilang.librarymanager.integrations.tiendanube.dto.response.TiendanubeProductResponse;
import com.rodrilang.librarymanager.integrations.tiendanube.dto.response.TiendanubeVariantResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.enums.TiendanubeImportAnalysisNameFormat.*;
import static org.junit.jupiter.api.Assertions.*;

class TiendanubeImportAnalysisAutomaticBookDataTest {

    @Test void normalTitleAuthorAndCollectiveNamesAreSeparated() {
        var normal = TiendanubeImportAnalysisAutomaticBookData.parseName(
                "Los des años - Mariano Abrevaya Dios", TITLE_AUTHOR);
        assertNull(normal.problem());
        assertEquals("Los des años", normal.title());
        assertEquals(List.of("Mariano Abrevaya Dios"), normal.authorNames());

        var multiple = TiendanubeImportAnalysisAutomaticBookData.parseName(
                "El entrevero - Liliana Heer y Guillermo Saavedra", TITLE_AUTHOR);
        assertNull(multiple.problem());
        assertEquals(List.of("Liliana Heer", "Guillermo Saavedra"), multiple.authorNames());

        var collective = TiendanubeImportAnalysisAutomaticBookData.parseName(
                "El universo en una tabla - AA. VV.", TITLE_AUTHOR);
        assertNull(collective.problem());
        assertEquals(List.of("AA. VV."), collective.authorNames());
    }

    @Test void alternateFormatAndDashesAreSupportedWithoutSplittingHyphenatedNames() {
        var reversed = TiendanubeImportAnalysisAutomaticBookData.parseName(
                "Anne Dufourmantelle – Defensa del secreto", AUTHOR_TITLE);
        assertNull(reversed.problem());
        assertEquals("Defensa del secreto", reversed.title());
        assertEquals(List.of("Anne Dufourmantelle"), reversed.authorNames());

        var titleWithDash = TiendanubeImportAnalysisAutomaticBookData.parseName(
                "Historia - segunda parte — Ana María Pérez-López", TITLE_AUTHOR);
        assertNull(titleWithDash.problem());
        assertEquals("Historia - segunda parte", titleWithDash.title());
        assertEquals(List.of("Ana María Pérez-López"), titleWithDash.authorNames());
    }

    @Test void genreAndTitlesWithoutAnIdentifiableAuthorRemainPending() {
        for (String remote : List.of(
                "Las Mareas Vivas - Antología Poética",
                "El hielo repentino - Antología poética",
                "Un Bichofeo en el Espinillo",
                "Libro - Edición 2024",
                "Libro - Poesía",
                "Libro - Borges"
        )) {
            var preview = TiendanubeImportAnalysisAutomaticBookData.parseName(remote, TITLE_AUTHOR);
            assertNotNull(preview.problem(), remote);
            assertTrue(preview.authorNames().isEmpty(), remote);
        }
    }

    @Test void optionalAuthorImportsMixedNamesWithoutInventingAnAuthor() {
        var noAuthor = TiendanubeImportAnalysisNameParser.parse("Entre mi hijo y yo", TITLE_AUTHOR_OPTIONAL);
        assertNull(noAuthor.problem());
        assertEquals("Entre mi hijo y yo", noAuthor.title());
        assertTrue(noAuthor.authorNames().isEmpty());

        var withAuthor = TiendanubeImportAnalysisNameParser.parse("Lo impensable - Leticia Martin", TITLE_AUTHOR_OPTIONAL);
        assertNull(withAuthor.problem());
        assertEquals("Lo impensable", withAuthor.title());
        assertEquals(List.of("Leticia Martin"), withAuthor.authorNames());

        var ambiguous = TiendanubeImportAnalysisNameParser.parse("Las Mareas Vivas - Antología Poética", TITLE_AUTHOR_OPTIONAL);
        assertNull(ambiguous.problem());
        assertEquals("Las Mareas Vivas - Antología Poética", ambiguous.title());
        assertTrue(ambiguous.authorNames().isEmpty());
    }

    @Test void explicitTitleOnlyFormatsPreserveOrDiscardSuffixAsSelected() {
        var full = TiendanubeImportAnalysisNameParser.parse("Las Mareas Vivas - Antología Poética", TITLE_ONLY);
        assertNull(full.problem());
        assertEquals("Las Mareas Vivas - Antología Poética", full.title());
        assertTrue(full.authorNames().isEmpty());

        var truncated = TiendanubeImportAnalysisNameParser.parse("Las Mareas Vivas - Antología Poética - 2ª edición", TITLE_BEFORE_SEPARATOR);
        assertNull(truncated.problem());
        assertEquals("Las Mareas Vivas", truncated.title());
        assertTrue(truncated.authorNames().isEmpty());

        var noSeparator = TiendanubeImportAnalysisNameParser.parse("Entre mi hijo y yo", TITLE_BEFORE_SEPARATOR);
        assertNull(noSeparator.problem());
        assertEquals("Entre mi hijo y yo", noSeparator.title());
        assertTrue(noSeparator.authorNames().isEmpty());

        var hyphenated = TiendanubeImportAnalysisNameParser.parse("Teórico-práctico — Edición especial", TITLE_BEFORE_SEPARATOR);
        assertNull(hyphenated.problem());
        assertEquals("Teórico-práctico", hyphenated.title());
    }

    @Test void allFormatsRejectBlankOrOverlongSelectedTitles() {
        for (var format : com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.enums.TiendanubeImportAnalysisNameFormat.values()) {
            assertNotNull(TiendanubeImportAnalysisNameParser.parse("  ", format).problem());
        }
        assertNotNull(TiendanubeImportAnalysisNameParser.parse("a".repeat(256), TITLE_ONLY).problem());
        assertNotNull(TiendanubeImportAnalysisNameParser.parse("a".repeat(256), TITLE_AUTHOR_OPTIONAL).problem());
        assertNotNull(TiendanubeImportAnalysisNameParser.parse("a".repeat(256) + " - autor", TITLE_BEFORE_SEPARATOR).problem());
    }

    @Test void mapsCurrentVariantMeasurementsCoverAndDescriptionIncludingZeroStock() {
        var variant = new TiendanubeVariantResponse(9L, null, null, new BigDecimal("35000"), 0,
                new BigDecimal("0.340"), new BigDecimal("13.5"), new BigDecimal("20"), BigDecimal.ZERO);
        var product = new TiendanubeProductResponse(4L, Map.of("es", "Defensa del secreto - Anne Dufourmantelle"),
                Map.of("es", "<p>Una descripción.</p>"), true, List.of(variant),
                List.of(new TiendanubeImageResponse(2L, "https://example.com/second.jpg", 2),
                        new TiendanubeImageResponse(1L, "https://example.com/first.jpg", 1)));
        var draft = TiendanubeImportAnalysisAutomaticBookData.from(product, variant,
                product.name().get("es"), TITLE_AUTHOR);
        var request = draft.toBookRequest(null, Set.of(2L));
        assertEquals("Defensa del secreto", request.title());
        assertEquals(Set.of(2L), request.authorIds());
        assertTrue(request.withoutIsbn());
        assertNull(request.isbn());
        assertEquals("https://example.com/first.jpg", request.coverUrl());
        assertEquals("Una descripción.", request.description());
        assertEquals(0, new BigDecimal("340").compareTo(request.weightGrams()));
        assertEquals(new BigDecimal("13.5"), request.widthCm());
        assertEquals(new BigDecimal("20"), request.heightCm());
        assertNull(request.depthCm());
        assertNull(request.publisherId());
        assertNull(request.language());
    }

    @Test void unknownStockOrInvalidPriceRequiresManualConfirmation() {
        var product = new TiendanubeProductResponse(4L, Map.of("es", "Libro - Ana Pérez"),
                null, true, List.of(), List.of());
        var noStock = new TiendanubeVariantResponse(9L, null, null, BigDecimal.TEN, null);
        var invalidPrice = new TiendanubeVariantResponse(9L, null, null, BigDecimal.ZERO, 3);
        assertThrows(BusinessException.class, () -> TiendanubeImportAnalysisAutomaticBookData.from(
                product, noStock, "Libro - Ana Pérez", TITLE_AUTHOR));
        assertThrows(BusinessException.class, () -> TiendanubeImportAnalysisAutomaticBookData.from(
                product, invalidPrice, "Libro - Ana Pérez", TITLE_AUTHOR));
    }
}
