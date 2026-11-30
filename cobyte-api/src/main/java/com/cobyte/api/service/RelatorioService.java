package com.cobyte.api.service;
import com.cobyte.api.dto.response.*;
import com.cobyte.api.repository.RelatorioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.time.LocalDateTime;
import java.util.*;
@Service @RequiredArgsConstructor @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class RelatorioService {
    private final RelatorioRepository repo;
    private final EscopoEmpresaService escopo;
    private final MetricasChamadoService metricas;
    private final ChamadoService chamados;
    public KpisResponse kpis(Long usuarioId) { return repo.kpis(escopo.empresaId(usuarioId)); }
    public List<GrupoContagemResponse> categorias(Long usuarioId) { return repo.porCategoria(escopo.empresaId(usuarioId)); }
    public List<GrupoContagemResponse> prioridades(Long usuarioId) { return repo.porPrioridade(escopo.empresaId(usuarioId)); }
    public List<EvolucaoMensalResponse> evolucao(int ano, Long usuarioId) { return repo.evolucao(ano, escopo.empresaId(usuarioId)); }
    public DashboardOperacionalResponse dashboard(Long usuarioId) {
        Long empresaId = escopo.empresaId(usuarioId);
        var r=metricas.resumo(usuarioId);
        Map<String,Long> distribuicao=new LinkedHashMap<>();
        repo.porPrioridade(empresaId).forEach(p->distribuicao.put(p.grupo(),p.quantidade()));
        return new DashboardOperacionalResponse(r.incidentesCriticos(),r.slasEmRisco(),
                repo.atividadesRecentes(LocalDateTime.now().minusHours(24), empresaId),distribuicao,
                repo.prioritarios(usuarioId, empresaId).stream().map(id->chamados.buscar(id,usuarioId)).toList());
    }
}
