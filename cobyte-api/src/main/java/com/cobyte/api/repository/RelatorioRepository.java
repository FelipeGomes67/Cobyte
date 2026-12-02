package com.cobyte.api.repository;
import com.cobyte.api.dto.response.*;
import com.cobyte.api.model.enums.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.*;
import java.util.*;
@Repository @RequiredArgsConstructor
public class RelatorioRepository {
    private final JdbcTemplate jdbc;
    public KpisResponse kpis(Long empresaId) {
        return jdbc.queryForObject("""
            SELECT avg(a.nota_avaliacao) nota,
              avg(extract(epoch FROM c.primeira_resposta_em-c.aberto_em)/60.0) resposta,
              100.0 * sum(CASE WHEN c.resolvido_em<=c.prazo_resolucao THEN 1 ELSE 0 END) /
                nullif(sum(CASE WHEN c.resolvido_em IS NOT NULL AND c.prazo_resolucao IS NOT NULL THEN 1 ELSE 0 END),0) sla,
              count(a.id) avaliacoes, count(c.primeira_resposta_em) respostas,
              sum(CASE WHEN c.resolvido_em IS NOT NULL AND c.prazo_resolucao IS NOT NULL THEN 1 ELSE 0 END) resolvidos
            FROM chamado c LEFT JOIN avaliacao a ON c.avaliacao_id=a.id WHERE c.empresa_id=?
            """,(rs,n)->new KpisResponse(numero(rs,"nota"),numero(rs,"resposta"),
                numero(rs,"sla"),rs.getLong("avaliacoes"),rs.getLong("respostas"),rs.getLong("resolvidos")), empresaId);
    }
    private Double numero(java.sql.ResultSet rs,String coluna) throws java.sql.SQLException {
        java.math.BigDecimal valor=rs.getBigDecimal(coluna);
        return valor==null?null:valor.doubleValue();
    }
    public List<GrupoContagemResponse> porCategoria(Long empresaId) {
        return agrupar("SELECT coalesce(categoria,'SEM_CLASSIFICACAO') grupo,count(*) quantidade FROM chamado WHERE empresa_id=? GROUP BY categoria",
                Arrays.stream(CategoriaChamado.values()).map(Enum::name).toList(), empresaId);
    }
    public List<GrupoContagemResponse> porPrioridade(Long empresaId) {
        return agrupar("SELECT coalesce(prioridade,'SEM_CLASSIFICACAO') grupo,count(*) quantidade FROM chamado WHERE empresa_id=? GROUP BY prioridade",
                Arrays.stream(Prioridade.values()).map(Enum::name).toList(), empresaId);
    }
    private List<GrupoContagemResponse> agrupar(String sql,List<String> nomes, Long empresaId) {
        Map<String,Long> m=new LinkedHashMap<>(); nomes.forEach(n->m.put(n,0L)); m.put("SEM_CLASSIFICACAO",0L);
        jdbc.query(sql,(org.springframework.jdbc.core.RowCallbackHandler)rs->m.put(rs.getString("grupo"),rs.getLong("quantidade")), empresaId);
        return m.entrySet().stream().map(e->new GrupoContagemResponse(e.getKey(),e.getValue())).toList();
    }
    public List<EvolucaoMensalResponse> evolucao(int ano, Long empresaId) {
        var inicio=LocalDate.of(ano,1,1).atStartOfDay(); var fim=inicio.plusYears(1);
        Map<Integer, Long> abertos = new HashMap<>(), resolvidos = new HashMap<>();
        jdbc.query("SELECT extract(month FROM aberto_em) mes, count(*) total FROM chamado WHERE empresa_id=? AND aberto_em>=? AND aberto_em<? GROUP BY extract(month FROM aberto_em)",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> abertos.put(rs.getInt("mes"), rs.getLong("total")), empresaId, inicio, fim);
        jdbc.query("SELECT extract(month FROM resolvido_em) mes, count(*) total FROM chamado WHERE empresa_id=? AND resolvido_em>=? AND resolvido_em<? GROUP BY extract(month FROM resolvido_em)",
                (org.springframework.jdbc.core.RowCallbackHandler) rs -> resolvidos.put(rs.getInt("mes"), rs.getLong("total")), empresaId, inicio, fim);
        return java.util.stream.IntStream.rangeClosed(1,12)
                .mapToObj(m -> new EvolucaoMensalResponse(m, abertos.getOrDefault(m,0L), resolvidos.getOrDefault(m,0L))).toList();
    }
    public long atividadesRecentes(LocalDateTime inicio, Long empresaId) {
        return jdbc.queryForObject("SELECT count(*) FROM historico h JOIN chamado c ON c.id=h.chamado_id WHERE h.alterado_em>=? AND c.empresa_id=?",Long.class,inicio,empresaId);
    }
    public List<Long> prioritarios(Long usuarioId, Long empresaId) {
        return jdbc.queryForList("""
            SELECT id FROM chamado WHERE empresa_id=? AND (responsavel_id=? OR EXISTS (
                SELECT 1 FROM chamado_tecnico ct WHERE ct.chamado_id=chamado.id AND ct.usuario_id=?
            )) AND status NOT IN ('RESOLVIDO','FECHADO','CANCELADO')
            ORDER BY CASE prioridade WHEN 'CRITICA' THEN 0 WHEN 'ALTA' THEN 1 WHEN 'MEDIA' THEN 2 WHEN 'BAIXA' THEN 3 ELSE 4 END,
              prazo_resolucao NULLS LAST,aberto_em,id LIMIT 10
            """,Long.class,empresaId,usuarioId,usuarioId);
    }
}
