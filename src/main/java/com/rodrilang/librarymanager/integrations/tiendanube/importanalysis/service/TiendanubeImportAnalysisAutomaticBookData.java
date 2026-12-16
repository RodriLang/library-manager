package com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.service;

import com.rodrilang.librarymanager.dto.request.BookRequest;
import com.rodrilang.librarymanager.exception.BusinessException;
import com.rodrilang.librarymanager.integrations.tiendanube.dto.response.TiendanubeImageResponse;
import com.rodrilang.librarymanager.integrations.tiendanube.dto.response.TiendanubeProductResponse;
import com.rodrilang.librarymanager.integrations.tiendanube.dto.response.TiendanubeVariantResponse;
import com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.enums.TiendanubeImportAnalysisNameFormat;
import org.jsoup.Jsoup;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Translates real remote metadata into the same bibliographic request used by manual resolution. */
record TiendanubeImportAnalysisAutomaticBookData(
        String title, List<String> authorNames, String description, String coverUrl,
        BigDecimal weightGrams, BigDecimal widthCm, BigDecimal heightCm, BigDecimal depthCm
) {
    static TiendanubeImportAnalysisAutomaticBookData from(
            TiendanubeProductResponse product, TiendanubeVariantResponse variant, String remoteName,
            TiendanubeImportAnalysisNameFormat nameFormat
    ) {
        var names = parseName(remoteName, nameFormat);
        if (names.problem() != null) throw new BusinessException(names.problem());
        if (variant.stock() == null || variant.stock() < 0) {
            throw new BusinessException("Tiendanube no informa un stock físico válido. Confirmalo manualmente.");
        }
        if (variant.price() == null || variant.price().signum() <= 0) {
            throw new BusinessException("Tiendanube no informa un precio de venta válido. Confirmalo manualmente.");
        }

        String description = product.description() == null ? null : product.description().get("es");
        if (description == null && product.description() != null) {
            description = product.description().values().stream().filter(v -> v != null && !v.isBlank()).findFirst().orElse(null);
        }
        // Store plain bibliographic text, not remote HTML markup.
        if (description != null) {
            description = Jsoup.parse(description).text();
            if (description.isBlank()) description = null;
        }

        String coverUrl = product.images() == null ? null : product.images().stream()
                .filter(i -> i != null && i.src() != null && !i.src().isBlank())
                .min(Comparator.comparing(i -> i.position() == null ? Integer.MAX_VALUE : i.position()))
                .map(TiendanubeImageResponse::src).map(String::trim).orElse(null);

        BigDecimal kilograms = positive(variant.weight());
        return new TiendanubeImportAnalysisAutomaticBookData(names.title(), names.authorNames(), description, coverUrl,
                kilograms == null ? null : kilograms.multiply(BigDecimal.valueOf(1000)),
                positive(variant.width()), positive(variant.height()), positive(variant.depth()));
    }

    BookRequest toBookRequest(String isbn, Set<Long> authorIds) {
        // No structured publisher, language, pages or publication date in Tiendanube product.
        return new BookRequest(isbn, isbn == null, title, null, description, null, null, null,
                coverUrl, null, null, null, weightGrams, widthCm, heightCm, depthCm, null, authorIds);
    }

    static TiendanubeImportAnalysisNameParser.NameParts parseName(
            String remoteName, TiendanubeImportAnalysisNameFormat format) {
        return TiendanubeImportAnalysisNameParser.parse(remoteName, format);
    }

    private static BigDecimal positive(BigDecimal value) {
        return value != null && value.signum() > 0 ? value : null;
    }
}
