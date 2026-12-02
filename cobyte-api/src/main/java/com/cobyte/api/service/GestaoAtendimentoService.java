package com.cobyte.api.service;

import com.cobyte.api.dto.response.*;
import com.cobyte.api.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
@PreAuthorize("hasRole('ADMIN')")
public class GestaoAtendimentoService {
    private final EscopoEmpresaService escopo;
    private final GestaoAtendimentoRepository gestao;
    private final RegistroAuditoriaRepository auditoria;

    public PaginaResponse<DesempenhoSuporteResponse> desempenho(Long usuarioId, int page) {
        return PaginaResponse.from(gestao.desempenho(escopo.empresaId(usuarioId), pagina(page))
                .map(DesempenhoSuporteResponse::from));
    }

    public PaginaResponse<AvaliacaoAdministracaoResponse> avaliacoes(Long usuarioId, Long tecnicoId, Integer nota,
            LocalDate inicio, LocalDate fim, int page) {
        validarPeriodo(inicio, fim);
        if (nota != null && (nota < 1 || nota > 5)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nota deve ser de 1 a 5");
        Long empresaId = escopo.empresaId(usuarioId);
        var resultados = gestao.avaliacoes(empresaId, tecnicoId, nota, inicio(inicio), fim(fim), pagina(page));
        Map<Long, Map<Long, AvaliacaoAdministracaoResponse.Tecnico>> equipes = new HashMap<>();
        if (!resultados.isEmpty()) {
            for (Object[] r : gestao.tecnicosDosChamados(empresaId, resultados.map(c -> c.getId()).getContent()))
                equipes.computeIfAbsent((Long) r[0], k -> new LinkedHashMap<>()).put((Long) r[1], new AvaliacaoAdministracaoResponse.Tecnico((Long) r[1], (String) r[2]));
        }
        return PaginaResponse.from(resultados.map(c -> {
            var equipe = equipes.computeIfAbsent(c.getId(), k -> new LinkedHashMap<>());
            var responsavel = c.getResponsavel();
            if (responsavel != null && responsavel.getEmpresa() != null && empresaId.equals(responsavel.getEmpresa().getId()))
                equipe.putIfAbsent(responsavel.getId(), new AvaliacaoAdministracaoResponse.Tecnico(responsavel.getId(), responsavel.getNome()));
            var a = c.getAvaliacao();
            return new AvaliacaoAdministracaoResponse(c.getIdPublico(), c.getProtocolo(), c.getTitulo(), c.getSolicitante().getNome(),
                    a.getNotaAvaliacao(), a.getComentarioAvaliacao(), a.getAvaliadoEm(), List.copyOf(equipe.values()));
        }));
    }

    public PaginaResponse<RegistroAuditoriaResponse> auditoria(Long usuarioId, String entidade, Long autorId,
            LocalDate inicio, LocalDate fim, int page) {
        validarPeriodo(inicio, fim);
        if (entidade != null && !Set.of("CHAMADO", "USUARIO", "SLA", "DIRETRIZES_IA", "ASSISTENTE_IA").contains(entidade))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tipo de registro inválido");
        Long empresaId = escopo.empresaId(usuarioId);
        return PaginaResponse.from(auditoria.findAll((root, q, cb) -> {
            var filtros = new ArrayList<jakarta.persistence.criteria.Predicate>();
            filtros.add(cb.equal(root.get("empresaId"), empresaId));
            if (entidade != null) filtros.add(cb.equal(root.get("entidade"), entidade));
            if (autorId != null) filtros.add(cb.equal(root.get("autorId"), autorId));
            if (inicio != null) filtros.add(cb.greaterThanOrEqualTo(root.get("ocorridoEm"), inicio(inicio)));
            if (fim != null) filtros.add(cb.lessThan(root.get("ocorridoEm"), fim(fim)));
            return cb.and(filtros.toArray(jakarta.persistence.criteria.Predicate[]::new));
        }, PageRequest.of(Math.max(0, page), 20, Sort.by(Sort.Direction.DESC, "ocorridoEm", "id")))
                .map(RegistroAuditoriaResponse::from));
    }

    private PageRequest pagina(int page) { return PageRequest.of(Math.max(0, page), 20); }
    private LocalDateTime inicio(LocalDate d) { return d == null ? null : d.atStartOfDay(); }
    private LocalDateTime fim(LocalDate d) { return d == null ? null : d.plusDays(1).atStartOfDay(); }
    private void validarPeriodo(LocalDate inicio, LocalDate fim) {
        if (inicio != null && fim != null && inicio.isAfter(fim))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Data inicial deve ser anterior à final");
    }
}
