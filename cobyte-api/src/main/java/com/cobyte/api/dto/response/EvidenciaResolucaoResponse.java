package com.cobyte.api.dto.response;

import com.cobyte.api.model.entity.EvidenciaResolucao;
import java.time.LocalDateTime;
import java.util.List;

public record EvidenciaResolucaoResponse(Long id, String descricao, Long tecnicoId, String tecnicoNome,
        LocalDateTime registradoEm, List<AnexoResponse> anexos) {
    public static EvidenciaResolucaoResponse from(EvidenciaResolucao e) {
        return new EvidenciaResolucaoResponse(e.getId(), e.getDescricao(), e.getTecnico().getId(), e.getTecnico().getNome(),
                e.getRegistradoEm(), e.getAnexos().stream().map(AnexoResponse::from).toList());
    }
}
