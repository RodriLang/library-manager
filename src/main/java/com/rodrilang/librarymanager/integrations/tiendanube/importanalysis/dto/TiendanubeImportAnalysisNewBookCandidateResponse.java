package com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.dto;

/** Lightweight selection projection; no need to download every page of candidates. */
public record TiendanubeImportAnalysisNewBookCandidateResponse(Long id, String remoteName) {}
