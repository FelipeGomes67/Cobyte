package com.cobyte.api.dto.response;

import com.cobyte.api.model.entity.RegistroAuditoria;
import java.time.LocalDateTime;

public record RegistroAuditoriaResponse(Long id, Long autorId, String autorNome, String autorPerfil,
        String acao, String entidade, String referencia, String antes, String depois, LocalDateTime ocorridoEm) {
    public static RegistroAuditoriaResponse from(RegistroAuditoria r) {
        return new RegistroAuditoriaResponse(r.getId(), r.getAutorId(), r.getAutorNome(), r.getAutorPerfil(),
                r.getAcao(), r.getEntidade(), r.getReferencia(), r.getAntes(), r.getDepois(), r.getOcorridoEm());
    }
}
