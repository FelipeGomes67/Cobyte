package com.cobyte.api.service;

import com.cobyte.api.dto.response.DashboardResponse;
import com.cobyte.api.dto.response.MetricasResumoResponse;
import com.cobyte.api.dto.response.PrioridadeContagemResponse;
import com.cobyte.api.model.enums.Prioridade;
import com.cobyte.api.repository.ChamadoRepository;
import com.cobyte.api.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumMap;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MetricasChamadoService {
    private final ChamadoRepository chamadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AcessoChamadoService acesso;

    public MetricasResumoResponse resumo(Long usuarioId) {
        var u = escopo(usuarioId);
        return resumir(acesso.ehSuporte(u) ? null : u.getId(), u.getEmpresa().getId());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardResponse dashboard(Long usuarioId) {
        var u = escopo(usuarioId);
        Long solicitanteId = acesso.ehSuporte(u) ? null : u.getId();
        var resumo = resumir(solicitanteId, u.getEmpresa().getId());
        var contagens = new EnumMap<Prioridade, Long>(Prioridade.class);
        long semClassificacao = 0;
        for (var item : chamadoRepository.contarPorPrioridade(solicitanteId, u.getEmpresa().getId())) {
            if (item.getPrioridade() == null) {
                semClassificacao = item.getQuantidade();
            } else {
                contagens.put(item.getPrioridade(), item.getQuantidade());
            }
        }
        var porPrioridade = Arrays.stream(Prioridade.values())
                .map(p -> new PrioridadeContagemResponse(p, contagens.getOrDefault(p, 0L)))
                .toList();
        return new DashboardResponse(resumo, porPrioridade, semClassificacao);
    }

    private com.cobyte.api.model.entity.Usuario escopo(Long usuarioId) {
        var usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado"));
        acesso.exigirEmpresaVinculada(usuario);
        return usuario;
    }

    private MetricasResumoResponse resumir(Long solicitanteId, Long empresaId) {
        var m = chamadoRepository.resumir(solicitanteId, empresaId, LocalDateTime.now());
        return new MetricasResumoResponse(m.getTotal(), m.getAbertos(), m.getEmAnalise(),
                m.getEmAtendimento(), m.getAguardandoCliente(), m.getResolvidos(), m.getFechados(),
                m.getResolvidosForaDoPrazo(), m.getIncidentesCriticos(), m.getSlasEmRisco());
    }
}
