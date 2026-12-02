package com.cobyte.api.dto.request;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
public record AtualizarInstrucoesIaRequest(@NotNull @Size(max = 6000) String instrucoesIa) {}
