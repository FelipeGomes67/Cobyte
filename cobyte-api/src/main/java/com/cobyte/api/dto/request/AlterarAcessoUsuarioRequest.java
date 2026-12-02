package com.cobyte.api.dto.request;
import jakarta.validation.constraints.NotNull;
public record AlterarAcessoUsuarioRequest(@NotNull Boolean ativo) {}
