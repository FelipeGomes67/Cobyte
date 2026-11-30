package com.cobyte.api.dto.request;

import jakarta.validation.constraints.*;

public record CriarAdministradorInicialRequest(
        @NotBlank @Size(max = 255) String nome,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8, max = 72) String senha) {}
