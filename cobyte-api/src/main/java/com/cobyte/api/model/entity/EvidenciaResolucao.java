package com.cobyte.api.model.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.*;

@Entity
@Table(name = "evidencia_resolucao", indexes = @Index(name = "idx_resolucao_chamado_data", columnList = "chamado_id,registrado_em,id"))
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class EvidenciaResolucao {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "chamado_id", nullable = false)
    private Chamado chamado;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "tecnico_id", nullable = false)
    private Usuario tecnico;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String descricao;
    @Column(name = "registrado_em", nullable = false, updatable = false)
    private LocalDateTime registradoEm;
    @OneToMany(mappedBy = "resolucao") @OrderBy("id ASC") @Builder.Default
    private List<Anexo> anexos = new ArrayList<>();
    @PrePersist void aoCriar() { if (registradoEm == null) registradoEm = LocalDateTime.now(); }
}
