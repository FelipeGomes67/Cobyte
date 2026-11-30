package com.cobyte.api.dto.request;
import jakarta.validation.constraints.*;
public record AtualizarPoliticaSlaRequest(
        @NotNull @Min(1) @Max(525600) Integer minutosPrimeiraResposta,
        @NotNull @Min(1) @Max(525600) Integer minutosResolucao) {
    @AssertTrue(message = "Primeira resposta não pode exceder o prazo de resolução")
    public boolean isPrazosCoerentes() {
        return minutosPrimeiraResposta == null || minutosResolucao == null || minutosPrimeiraResposta <= minutosResolucao;
    }
}
