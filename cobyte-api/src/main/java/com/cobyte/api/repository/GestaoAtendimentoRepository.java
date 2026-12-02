package com.cobyte.api.repository;

import com.cobyte.api.model.entity.Chamado;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.*;

public interface GestaoAtendimentoRepository extends org.springframework.data.repository.Repository<Chamado, Long> {
    @EntityGraph(attributePaths = {"avaliacao", "solicitante", "responsavel", "responsavel.empresa"})
    @Query("""
        select c from Chamado c join c.avaliacao a where c.empresa.id = :empresaId
        and (:nota is null or a.notaAvaliacao = :nota)
        and (:inicio is null or a.avaliadoEm >= :inicio) and (:fim is null or a.avaliadoEm < :fim)
        and (:tecnicoId is null or c.responsavel.id = :tecnicoId or exists
            (select t.id from c.tecnicos t where t.id = :tecnicoId and t.empresa.id = :empresaId))
        order by a.avaliadoEm desc, c.id desc
        """)
    Page<Chamado> avaliacoes(@Param("empresaId") Long empresaId, @Param("tecnicoId") Long tecnicoId,
        @Param("nota") Integer nota, @Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim, Pageable pagina);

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
