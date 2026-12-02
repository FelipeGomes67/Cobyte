package com.cobyte.api.repository;

import com.cobyte.api.model.entity.Chamado;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.*;

public interface GestaoAtendimentoRepository extends org.springframework.data.repository.Repository<Chamado, Long>, JpaSpecificationExecutor<Chamado> {
    @EntityGraph(attributePaths = {"avaliacao", "solicitante", "responsavel", "responsavel.empresa"})
    @Override
    Page<Chamado> findAll(org.springframework.data.jpa.domain.Specification<Chamado> spec, Pageable pagina);

    default Page<Chamado> avaliacoes(Long empresaId, Long tecnicoId, Integer nota,
                                    LocalDateTime inicio, LocalDateTime fim, Pageable pagina) {
        // Não gera "? IS NULL": PostgreSQL exige tipo definido para parâmetros opcionais ausentes.
        org.springframework.data.jpa.domain.Specification<Chamado> filtro = (root, query, cb) -> {
            var avaliacao = root.join("avaliacao");
            var condicoes = new ArrayList<jakarta.persistence.criteria.Predicate>();
            condicoes.add(cb.equal(root.get("empresa").get("id"), empresaId));
            if (nota != null) condicoes.add(cb.equal(avaliacao.get("notaAvaliacao"), nota));
            if (inicio != null) condicoes.add(cb.greaterThanOrEqualTo(avaliacao.get("avaliadoEm"), inicio));
            if (fim != null) condicoes.add(cb.lessThan(avaliacao.get("avaliadoEm"), fim));
            if (tecnicoId != null) {
                var equipe = query.subquery(Long.class);
                var participante = equipe.correlate(root).join("tecnicos");
                equipe.select(participante.get("id")).where(cb.equal(participante.get("id"), tecnicoId),
                        cb.equal(participante.get("empresa").get("id"), empresaId));
                condicoes.add(cb.or(cb.equal(root.get("responsavel").get("id"), tecnicoId), cb.exists(equipe)));
            }
            return cb.and(condicoes.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return findAll(filtro, PageRequest.of(pagina.getPageNumber(), pagina.getPageSize(),
                Sort.by(Sort.Direction.DESC, "avaliacao.avaliadoEm", "id")));
    }

    @Query("select c.id, t.id, t.nome from Chamado c join c.tecnicos t where c.empresa.id = :empresaId and t.empresa.id = :empresaId and c.id in :ids order by t.nome, t.id")
    List<Object[]> tecnicosDosChamados(@Param("empresaId") Long empresaId, @Param("ids") List<Long> ids);

    interface Desempenho {
        Long getTecnicoId(); String getNome(); Boolean getAtivo();
        Long getChamados(); Long getConcluidos(); Long getAtivos();
        Double getMedia(); Long getAvaliacoes(); Long getComSla(); Long getNoPrazo();
    }

    // EXISTS impede que um técnico responsável e participante conte duas vezes o mesmo chamado.
    @Query(value = """
        select u.id as tecnicoId, u.nome as nome, u.aprovado as ativo,
          count(c.id) as chamados,
          sum(case when c.status in ('RESOLVIDO','FECHADO') then 1 else 0 end) as concluidos,
          sum(case when c.status not in ('RESOLVIDO','FECHADO','CANCELADO') then 1 else 0 end) as ativos,
          avg(a.nota_avaliacao) as media, count(a.id) as avaliacoes,
          sum(case when c.status in ('RESOLVIDO','FECHADO') and c.prazo_resolucao is not null and c.resolvido_em is not null then 1 else 0 end) as comSla,
          sum(case when c.status in ('RESOLVIDO','FECHADO') and c.resolvido_em <= c.prazo_resolucao then 1 else 0 end) as noPrazo
        from usuario u left join chamado c on c.empresa_id = u.empresa_id
          and (c.responsavel_id = u.id or exists (select 1 from chamado_tecnico t where t.chamado_id = c.id and t.usuario_id = u.id))
        left join avaliacao a on a.id = c.avaliacao_id
        where u.empresa_id = :empresaId and u.perfil = 'SUPORTE'
        group by u.id, u.nome, u.aprovado order by u.nome, u.id
        """, countQuery = "select count(*) from usuario where empresa_id = :empresaId and perfil = 'SUPORTE'", nativeQuery = true)
    Page<Desempenho> desempenho(@Param("empresaId") Long empresaId, Pageable pagina);
}
