package com.cobyte.api.dto.response;

import com.cobyte.api.repository.GestaoAtendimentoRepository.Desempenho;

public record DesempenhoSuporteResponse(Long tecnicoId, String nome, boolean ativo, long chamados,
        long concluidos, long ativos, Double media, long avaliacoes, long comSla, long noPrazo) {
    public static DesempenhoSuporteResponse from(Desempenho d) {
        return new DesempenhoSuporteResponse(d.getTecnicoId(), d.getNome(), Boolean.TRUE.equals(d.getAtivo()),
                d.getChamados(), d.getConcluidos(), d.getAtivos(), d.getMedia(), d.getAvaliacoes(), d.getComSla(), d.getNoPrazo());
    }
}
