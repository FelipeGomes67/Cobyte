package com.cobyte.api.dto.response;
import com.cobyte.api.model.enums.Prioridade;
public record PoliticaSlaEmpresaResponse(Prioridade prioridade, Integer minutosPrimeiraResposta,
        Integer minutosResolucao, boolean personalizada) {}
