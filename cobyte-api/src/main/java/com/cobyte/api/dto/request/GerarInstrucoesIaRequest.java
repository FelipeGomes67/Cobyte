package com.cobyte.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GerarInstrucoesIaRequest(
        @NotBlank(message = "Descreva o negócio da empresa")
        @Size(min = 10, max = 1000, message = "A descrição do negócio deve ter entre 10 e 1000 caracteres")
        String descricaoNegocio) {
    public GerarInstrucoesIaRequest {
        if (descricaoNegocio != null) descricaoNegocio = descricaoNegocio.strip();
    }
}
