package com.cobyte.api.dto;

import com.cobyte.api.model.entity.AssistenteEmpresa;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Aceita rascunhos incompletos; ramo e essenciais são exigidos ao gerar diretrizes. */
public record DadosAssistenteEmpresa(
        @NotNull @Size(max = 120) String ramo,
        @NotNull @Size(max = 120) String ramoOutro,
        @NotNull @Size(max = 160) String regimeOperacao,
        @NotNull @Size(max = 600) String sistemasCriticos,
        @NotNull @Size(max = 500) String sistemasInternos,
        @NotNull @Size(max = 1800) String informacoesAdicionais) {
    public static DadosAssistenteEmpresa from(AssistenteEmpresa dados) {
        return dados == null ? new DadosAssistenteEmpresa("", "", "", "", "", "")
                : new DadosAssistenteEmpresa(texto(dados.getRamo()), texto(dados.getRamoOutro()),
                texto(dados.getRegimeOperacao()), texto(dados.getSistemasCriticos()),
                texto(dados.getSistemasInternos()), texto(dados.getInformacoesAdicionais()));
    }
    private static String texto(String valor) { return valor == null ? "" : valor; }
}
