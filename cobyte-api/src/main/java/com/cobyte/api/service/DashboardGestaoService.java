package com.cobyte.api.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.LocalDateTime;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional(readOnly=true)
@PreAuthorize("hasRole('ADMIN')")
public class DashboardGestaoService {
    private final EscopoEmpresaService escopo;
    private final NamedParameterJdbcTemplate jdbc;
    public record Suporte(Long id,String nome,long resolvidos,long ativos,Double media,long avaliacoes) {}
    public record Cliente(Long id,String nome,long chamados) {}
    public record Dashboard(long total,long ativos,long concluidos,long aguardando,long cancelados,
        long vencidos,Double media,long avaliacoes,List<Suporte> melhoresNotas,List<Suporte> maisResolvidos,List<Cliente> maisSolicitam) {}

    public Dashboard obter(Long usuarioId,int dias) {
        if(!Set.of(0,7,30,90).contains(dias)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Período inválido");
        var p=new HashMap<String,Object>();
        p.put("empresa",escopo.empresaId(usuarioId)); p.put("agora",LocalDateTime.now());
        p.put("inicio",dias==0?LocalDateTime.of(1970,1,1,0,0):LocalDateTime.now().minusDays(dias));
        var totais=jdbc.queryForMap("""
            select count(c.id) as total,
              coalesce(sum(case when c.status not in ('RESOLVIDO','FECHADO','CANCELADO') then 1 else 0 end),0) as ativos,
              coalesce(sum(case when c.status in ('RESOLVIDO','FECHADO') then 1 else 0 end),0) as concluidos,
              coalesce(sum(case when c.status='AGUARDANDO_CLIENTE' then 1 else 0 end),0) as aguardando,
              coalesce(sum(case when c.status='CANCELADO' then 1 else 0 end),0) as cancelados,
              coalesce(sum(case when c.status in ('ABERTO','EM_ANALISE','EM_ATENDIMENTO') and c.prazo_resolucao<:agora and coalesce(c.prioridade,'')<>'MELHORIA' then 1 else 0 end),0) as vencidos,
              avg(a.nota_avaliacao) as media,count(a.id) as avaliacoes
            from chamado c left join avaliacao a on a.id=c.avaliacao_id
            where c.empresa_id=:empresa and c.aberto_em>=:inicio
            """,p);
        // Uma linha por chamado/técnico, mesmo quando responsável também participa.
        String ranking="""
            select u.id,u.nome,
              coalesce(sum(case when c.status in ('RESOLVIDO','FECHADO') then 1 else 0 end),0) as resolvidos,
              coalesce(sum(case when c.status not in ('RESOLVIDO','FECHADO','CANCELADO') then 1 else 0 end),0) as ativos,
              avg(a.nota_avaliacao) as media,count(a.id) as avaliacoes
            from usuario u join chamado c on c.empresa_id=u.empresa_id and c.aberto_em>=:inicio
              and (c.responsavel_id=u.id or exists(select 1 from chamado_tecnico t where t.chamado_id=c.id and t.usuario_id=u.id))
            left join avaliacao a on a.id=c.avaliacao_id
            where u.empresa_id=:empresa and u.perfil='SUPORTE'
            group by u.id,u.nome
            """;
        org.springframework.jdbc.core.RowMapper<Suporte> mapper=(rs,i)->new Suporte(rs.getLong("id"),rs.getString("nome"),
            rs.getLong("resolvidos"),rs.getLong("ativos"),rs.getObject("media")==null?null:rs.getDouble("media"),rs.getLong("avaliacoes"));
        var notas=jdbc.query(ranking+" having count(a.id)>0 order by media desc,avaliacoes desc,u.nome,u.id limit 5",p,mapper);
        var resolvidos=jdbc.query(ranking+" having sum(case when c.status in ('RESOLVIDO','FECHADO') then 1 else 0 end)>0 order by resolvidos desc,u.nome,u.id limit 5",p,mapper);
        var clientes=jdbc.query("""
            select u.id,u.nome,count(c.id) as chamados from usuario u join chamado c on c.solicitante_id=u.id
            and c.empresa_id=u.empresa_id and c.aberto_em>=:inicio
            where u.empresa_id=:empresa and u.perfil='CLIENTE'
            group by u.id,u.nome order by chamados desc,u.nome,u.id limit 5
            """,p,(rs,i)->new Cliente(rs.getLong("id"),rs.getString("nome"),rs.getLong("chamados")));
        return new Dashboard(n(totais,"total"),n(totais,"ativos"),n(totais,"concluidos"),n(totais,"aguardando"),
            n(totais,"cancelados"),n(totais,"vencidos"),totais.get("media")==null?null:((Number)totais.get("media")).doubleValue(),
            n(totais,"avaliacoes"),notas,resolvidos,clientes);
    }
    private long n(Map<String,Object> m,String campo) { return ((Number)m.get(campo)).longValue(); }
}
