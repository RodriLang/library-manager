package com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.dto;

import java.util.List;

/** Snapshot-only preview. A non-null problem requires manual resolution. */
public record TiendanubeImportAnalysisNewBookPreviewResponse(
        Long id, String remoteName, String title, List<String> authorNames, String problem
) {}
