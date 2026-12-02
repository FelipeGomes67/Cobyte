package com.cobyte.api.dto.response;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record AvaliacaoAdministracaoResponse(UUID chamadoId, String protocolo, String titulo, String solicitante,
        int nota, String comentario, LocalDateTime avaliadoEm, List<Tecnico> tecnicos) {
    public record Tecnico(Long id, String nome) {}
}
