package com.cobyte.api.model.entity;

import com.cobyte.api.model.enums.Prioridade;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;

@Entity
@Table(name = "empresa_politica_sla", uniqueConstraints = @UniqueConstraint(name = "uk_empresa_sla_prioridade", columnNames = {"empresa_id", "prioridade"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@org.hibernate.annotations.Check(constraints = "prioridade in ('CRITICA','ALTA','MEDIA','BAIXA') and minutos_primeira_resposta between 1 and 525600 and minutos_resolucao between 1 and 525600 and minutos_primeira_resposta <= minutos_resolucao")
public class EmpresaPoliticaSla {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;
    @NotNull @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private Prioridade prioridade;
    @Min(1) @Max(525600) @Column(nullable = false)
    private int minutosPrimeiraResposta;
    @Min(1) @Max(525600) @Column(nullable = false)
    private int minutosResolucao;
}
