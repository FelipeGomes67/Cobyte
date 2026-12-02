package com.cobyte.api.dto.request;

import jakarta.validation.constraints.*;

public record RegistrarResolucaoRequest(@NotBlank @Size(min = 10, max = 4000) String descricao) {}
