package com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.dto;

import com.rodrilang.librarymanager.integrations.tiendanube.importanalysis.enums.TiendanubeImportAnalysisNameFormat;
import jakarta.validation.constraints.NotNull;

/** An explicit convention is required; ambiguous authors are never created automatically. */
public record TiendanubeImportAnalysisAutoCreateBookRequest(@NotNull TiendanubeImportAnalysisNameFormat nameFormat) {}
