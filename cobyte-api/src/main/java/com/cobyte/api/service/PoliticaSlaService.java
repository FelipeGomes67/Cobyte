package com.cobyte.api.service;

import com.cobyte.api.model.entity.Chamado;
import com.cobyte.api.model.enums.Prioridade;
import com.cobyte.api.repository.EmpresaPoliticaSlaRepository;
import com.cobyte.api.repository.PoliticaSlaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PoliticaSlaService {
    private final EmpresaPoliticaSlaRepository empresas;
    private final PoliticaSlaRepository padroes;

    public record Prazos(Integer minutosPrimeiraResposta, Integer minutosResolucao, boolean personalizada) {}

    public static Prazos padrao(Prioridade prioridade) {
        if (prioridade == null || prioridade == Prioridade.MELHORIA) return new Prazos(null, null, false);
        return new Prazos(120, switch (prioridade) {
            case CRITICA -> 120;
            case ALTA -> 240;
            case MEDIA -> 720;
            case BAIXA -> 2880;
            case MELHORIA -> throw new IllegalStateException();
        }, false);
    }

    @Transactional(readOnly = true)
    public Prazos resolver(Long empresaId, Prioridade prioridade) {
        var seguro = padrao(prioridade);
        if (seguro.minutosResolucao() == null) return seguro;
        if (empresaId == null) throw new IllegalArgumentException("Empresa obrigatória para calcular SLA");
        var propria = empresas.findByEmpresaIdAndPrioridade(empresaId, prioridade);
        if (propria.isPresent()) {
            var p = propria.get();
            return new Prazos(p.getMinutosPrimeiraResposta(), p.getMinutosResolucao(), true);
        }
        return padroes.findByPrioridade(prioridade)
                .map(p -> new Prazos(p.getMinutosPrimeiraResposta(), p.getMinutosResolucao(), false))
                .orElse(seguro);
    }

    // Chamado bloqueado para escrita pelo serviço chamador. Configurações não recalculam chamados em lote.
    public void recalcularPrazos(Chamado chamado) {
        var p = resolver(chamado.getEmpresa().getId(), chamado.getPrioridade());
        if (p.minutosResolucao() == null || chamado.getAbertoEm() == null) {
            chamado.setPrazoPrimeiraResposta(null);
            chamado.setPrazoResolucao(null);
            return;
        }
        var inicio = chamado.getAbertoEm().plus(chamado.duracaoPausasEncerradas());
        chamado.setPrazoResolucao(inicio.plusMinutes(p.minutosResolucao()));
        // Um SLA de primeira resposta já concluído mantém o prazo histórico utilizado.
        if (chamado.getPrimeiraRespostaEm() == null)
            chamado.setPrazoPrimeiraResposta(inicio.plusMinutes(p.minutosPrimeiraResposta()));
    }
}
