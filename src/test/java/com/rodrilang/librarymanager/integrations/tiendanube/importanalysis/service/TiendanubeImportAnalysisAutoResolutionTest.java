package com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.service;

import com.fasterxml.jackson.databind.node.LongNode;
import com.rodrilang.librarymanager.dto.request.BookRequest;
import com.rodrilang.librarymanager.dto.response.BookDetailResponse;
import com.rodrilang.librarymanager.enums.BookCondition;
import com.rodrilang.librarymanager.exception.BusinessException;
import com.rodrilang.librarymanager.integrations.tiendanube.client.TiendanubeClient;
import com.rodrilang.librarymanager.integrations.tiendanube.dto.response.TiendanubeProductResponse;
import com.rodrilang.librarymanager.integrations.tiendanube.dto.response.TiendanubeVariantResponse;
import com.rodrilang.librarymanager.integrations.tiendanube.entity.TiendanubeProductLink;
import com.rodrilang.librarymanager.integrations.tiendanube.entity.TiendanubeStore;
import com.rodrilang.librarymanager.integrations.tiendanube.enums.TiendanubeInventoryStatus;
import com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.dto.TiendanubeImportAnalysisCreateInventoryRequest;
import com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.enums.TiendanubeImportAnalysisItemStatus;
import com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.enums.TiendanubeImportAnalysisMatchType;
import com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.model.TiendanubeImportAnalysisItemLock;
import com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.model.TiendanubeImportAnalysisParsedIdentifier;
import com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.repository.TiendanubeImportAnalysisItemWriteRepository;
import com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.repository.TiendanubeImportAnalysisRunRepository;
import com.rodrilang.librarymanager.integrations.tiendanube.job.service.TiendanubeJobRequestService;
import com.rodrilang.librarymanager.integrations.tiendanube.management.service.BookstoreCommercialCategoryService;
import com.rodrilang.librarymanager.integrations.tiendanube.management.service.TiendanubeIgnoredPublicationService;
import com.rodrilang.librarymanager.integrations.tiendanube.repository.TiendanubeProductLinkRepository;
import com.rodrilang.librarymanager.integrations.tiendanube.repository.TiendanubeStoreRepository;
import com.rodrilang.librarymanager.inventory.pricing.model.InventoryPriceSource;
import com.rodrilang.librarymanager.isbn.model.ParsedIsbn;
import com.rodrilang.librarymanager.model.Author;
import com.rodrilang.librarymanager.model.Book;
import com.rodrilang.librarymanager.model.Bookstore;
import com.rodrilang.librarymanager.model.Inventory;
import com.rodrilang.librarymanager.repository.BookRepository;
import com.rodrilang.librarymanager.repository.InventoryRepository;
import com.rodrilang.librarymanager.service.AuthorService;
import com.rodrilang.librarymanager.service.BookService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.enums.TiendanubeImportAnalysisNameFormat.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TiendanubeImportAnalysisAutoResolutionTest {
    private static final String NAME = "Defensa del secreto - Anne Dufourmantelle";
    private final TiendanubeImportAnalysisItemWriteRepository items = mock(TiendanubeImportAnalysisItemWriteRepository.class);
    private final TiendanubeImportAnalysisRunRepository runs = mock(TiendanubeImportAnalysisRunRepository.class);
    private final InventoryRepository inventories = mock(InventoryRepository.class);
    private final TiendanubeProductLinkRepository links = mock(TiendanubeProductLinkRepository.class);
    private final TiendanubeJobRequestService jobs = mock(TiendanubeJobRequestService.class);
    private final TiendanubeImportAnalysisInventoryService analysisInventory = mock(TiendanubeImportAnalysisInventoryService.class);
    private final BookService books = mock(BookService.class);
    private final TiendanubeClient client = mock(TiendanubeClient.class);
    private final BookstoreCommercialCategoryService categories = mock(BookstoreCommercialCategoryService.class);
    private final AuthorService authors = mock(AuthorService.class);
    private final BookRepository catalog = mock(BookRepository.class);
    private final TiendanubeStoreRepository stores = mock(TiendanubeStoreRepository.class);
    private final TiendanubeIgnoredPublicationService ignored = mock(TiendanubeIgnoredPublicationService.class);
    private final TiendanubeImportAnalysisIdentifierService identifiers = mock(TiendanubeImportAnalysisIdentifierService.class);
    private final TiendanubeImportAnalysisTextMatcher matcher = mock(TiendanubeImportAnalysisTextMatcher.class);

    private final TiendanubeImportAnalysisResolutionItemService service = new TiendanubeImportAnalysisResolutionItemService(
            items, runs, inventories, links, jobs, analysisInventory, books, client, categories,
            authors, catalog, stores, ignored, identifiers, matcher, new TiendanubeImportAnalysisResultFactory());

    private void setupItem(TiendanubeImportAnalysisItemStatus status, String name) {
        when(items.lockItem(1L, 2L, 3L)).thenReturn(Optional.of(
                new TiendanubeImportAnalysisItemLock(2L, 1L, 3L, 4L, 5L, 6L, 7L,
                        "old-sku", status, null, null, name)));
    }
    private TiendanubeVariantResponse setupRemote() {
        setupItem(TiendanubeImportAnalysisItemStatus.NOT_IN_CATALOG, NAME);
        when(stores.findByBookstoreIdAndActiveTrue(3L)).thenReturn(Optional.of(TiendanubeStore.builder()
                .id(4L).storeId(5L).tokenValid(true).active(true).build()));
        when(ignored.ignoredIds(3L)).thenReturn(Set.of());
        var exactVariant = new TiendanubeVariantResponse(7L, "9780306406157", null,
                new BigDecimal("35000"), 2, new BigDecimal("0.4"), null, null, null);
        var otherVariant = new TiendanubeVariantResponse(99L, "other", null, BigDecimal.ONE, 99);
        when(client.getProduct(5L, 6L)).thenReturn(new TiendanubeProductResponse(6L, Map.of("es", NAME),
                null, true, List.of(otherVariant, exactVariant), List.of(), List.of(LongNode.valueOf(15L))));
        when(identifiers.resolve(exactVariant)).thenReturn(new TiendanubeImportAnalysisParsedIdentifier(
                ParsedIsbn.fromIsbn13("9780306406157", "9780306406157"), "SKU",
                TiendanubeImportAnalysisMatchType.EXACT_SKU));
        return exactVariant;
    }

    @Test void createsCatalogInventoryAndLinkUsingExactVariantAndNeverEnqueuesRemoteWrites() {
        setupRemote();
        when(authors.findOrCreateByName("Anne Dufourmantelle")).thenReturn(Author.builder().id(20L).build());
        var detail = mock(BookDetailResponse.class);
        when(detail.id()).thenReturn(21L);
        when(books.create(any())).thenReturn(detail);
        var inventory = Inventory.builder().id(22L).bookstore(Bookstore.builder().id(3L).build())
                .book(Book.builder().id(21L).active(true).build()).active(true).condition(BookCondition.NEW).build();
        when(analysisInventory.createOrReactivate(eq(3L), any())).thenReturn(inventory);
        when(items.markResolved(eq(2L), eq(22L), any())).thenReturn(true);

        assertEquals(22L, service.autoCreateBookAndResolve(1L, 2L, 3L, TITLE_AUTHOR));
        var bookRequest = ArgumentCaptor.forClass(BookRequest.class);
        verify(books).create(bookRequest.capture());
        assertEquals("Defensa del secreto", bookRequest.getValue().title());
        assertEquals("9780306406157", bookRequest.getValue().isbn());
        assertEquals(Set.of(20L), bookRequest.getValue().authorIds());
        assertEquals(0, new BigDecimal("400").compareTo(bookRequest.getValue().weightGrams()));

        var inventoryRequest = ArgumentCaptor.forClass(TiendanubeImportAnalysisCreateInventoryRequest.class);
        verify(analysisInventory).createOrReactivate(eq(3L), inventoryRequest.capture());
        assertEquals(2, inventoryRequest.getValue().initialStock());
        assertEquals(new BigDecimal("35000"), inventoryRequest.getValue().salePrice());
        assertEquals(InventoryPriceSource.TIENDANUBE_IMPORT, inventoryRequest.getValue().resolvedPriceSource());
        assertFalse(inventoryRequest.getValue().shouldSyncStock());
        var link = ArgumentCaptor.forClass(TiendanubeProductLink.class);
        verify(links).save(link.capture());
        assertEquals(7L, link.getValue().getTiendanubeVariantId());
        assertEquals("9780306406157", link.getValue().getSku());
        assertEquals(TiendanubeInventoryStatus.LINKED, inventory.getTiendanubeStatus());
        verify(categories).assignRemoteCategoriesIfEmpty(3L, 22L, List.of(15L));
        verify(runs).refreshCounts(1L);
        verify(client, times(1)).getProduct(5L, 6L);
        verifyNoInteractions(jobs);
    }

    @Test void createsBookWithoutAnAuthorOrIsbnInExplicitTitleMode() {
        setupRemote();
        String name = "Entre mi hijo y yo";
        setupItem(TiendanubeImportAnalysisItemStatus.NOT_IN_CATALOG, name);
        var exactVariant = new TiendanubeVariantResponse(7L, null, null, new BigDecimal("27000"), 1);
        when(client.getProduct(5L, 6L)).thenReturn(new TiendanubeProductResponse(6L, Map.of("es", name),
                null, true, List.of(exactVariant), List.of()));
        when(identifiers.resolve(exactVariant)).thenReturn(null);
        var detail = mock(BookDetailResponse.class);
        when(detail.id()).thenReturn(21L);
        when(books.create(any())).thenReturn(detail);
        var inventory = Inventory.builder().id(22L).bookstore(Bookstore.builder().id(3L).build())
                .book(Book.builder().id(21L).active(true).build()).active(true).condition(BookCondition.NEW).build();
        when(analysisInventory.createOrReactivate(eq(3L), any())).thenReturn(inventory);
        when(items.markResolved(eq(2L), eq(22L), any())).thenReturn(true);

        assertEquals(22L, service.autoCreateBookAndResolve(1L, 2L, 3L, TITLE_AUTHOR_OPTIONAL));
        var request = ArgumentCaptor.forClass(BookRequest.class);
        verify(books).create(request.capture());
        assertEquals(name, request.getValue().title());
        assertTrue(request.getValue().withoutIsbn());
        assertTrue(request.getValue().authorIds().isEmpty());
        verify(matcher).scoreCatalogByTitleAndAuthor(name, "");
        verifyNoInteractions(authors, jobs);
    }

    @Test void ambiguousOrClosedCasesDoNotReadRemoteOrCreateAnything() {
        setupItem(TiendanubeImportAnalysisItemStatus.NOT_IN_CATALOG, "Las Mareas Vivas - Antología Poética");
        assertThrows(BusinessException.class, () -> service.autoCreateBookAndResolve(1L, 2L, 3L, TITLE_AUTHOR));
        setupItem(TiendanubeImportAnalysisItemStatus.RESOLVED, NAME);
        assertThrows(BusinessException.class, () -> service.autoCreateBookAndResolve(1L, 2L, 3L, TITLE_AUTHOR));
        verifyNoInteractions(client, books, analysisInventory, links, authors, jobs);
    }

    @Test void catalogDuplicateKeepsTheCaseUnresolved() {
        setupRemote();
        when(catalog.existsByTitleSort("defensa del secreto")).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.autoCreateBookAndResolve(1L, 2L, 3L, TITLE_AUTHOR));
        verify(books, never()).create(any());
        verifyNoInteractions(authors, analysisInventory, jobs);
        verify(items, never()).markResolved(anyLong(), anyLong(), any());
    }

    @Test void changingRemoteTitleAfterPreviewCannotCreateUnreviewedBook() {
        var variant = setupRemote();
        when(client.getProduct(5L, 6L)).thenReturn(new TiendanubeProductResponse(6L,
                Map.of("es", "Otro libro - Otra Autora"), null, true, List.of(variant), List.of()));
        assertThrows(BusinessException.class, () -> service.autoCreateBookAndResolve(1L, 2L, 3L, TITLE_AUTHOR));
        verifyNoInteractions(books, authors, analysisInventory, jobs);
    }

    @Test void tenantScopedLockPreventsUsingAnotherBookstoresAnalysis() {
        when(items.lockItem(1L, 2L, 999L)).thenReturn(Optional.empty());
        assertThrows(BusinessException.class, () -> service.autoCreateBookAndResolve(1L, 2L, 999L, TITLE_AUTHOR));
        verifyNoInteractions(client, books, analysisInventory, jobs);
    }
}
