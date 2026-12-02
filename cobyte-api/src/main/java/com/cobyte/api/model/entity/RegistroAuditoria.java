package com.cobyte.api.model.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/** Registro independente do alvo: excluir chamado/usuário não apaga a rastreabilidade. */
@Entity
@Table(name = "registro_auditoria", indexes = @Index(name = "idx_auditoria_empresa_data", columnList = "empresa_id,ocorrido_em,id"))
@Getter @NoArgsConstructor @AllArgsConstructor @Builder
public class RegistroAuditoria {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;
    @Column(updatable = false)
    private Long autorId;
    @Column(nullable = false, updatable = false)
    private String autorNome;
    @Column(nullable = false, updatable = false, length = 30)
    private String autorPerfil;
    @Column(nullable = false, updatable = false, length = 60)
    private String acao;
    @Column(nullable = false, updatable = false, length = 30)
    private String entidade;
    @Column(nullable = false, updatable = false)
    private String referencia;
    @Column(columnDefinition = "TEXT", updatable = false)
    private String antes;
    @Column(columnDefinition = "TEXT", updatable = false)
    private String depois;
    @Column(name = "ocorrido_em", nullable = false, updatable = false)
    private LocalDateTime ocorridoEm;
}
