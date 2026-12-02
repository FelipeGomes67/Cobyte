package com.cobyte.api.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.*;

/** Dados editáveis do formulário; só instrucoesIa participa da triagem. */
@Embeddable
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class AssistenteEmpresa {
    @Column(name = "assistente_ramo", length = 120) private String ramo;
    @Column(name = "assistente_ramo_outro", length = 120) private String ramoOutro;
    @Column(name = "assistente_regime_operacao", length = 160) private String regimeOperacao;
    @Column(name = "assistente_sistemas_criticos", length = 600) private String sistemasCriticos;
    @Column(name = "assistente_sistemas_internos", length = 500) private String sistemasInternos;
    @Column(name = "assistente_informacoes_adicionais", length = 1800) private String informacoesAdicionais;
}
