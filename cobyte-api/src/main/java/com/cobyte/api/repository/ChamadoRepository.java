package com.cobyte.api.repository;

import com.cobyte.api.model.entity.Chamado;
import com.cobyte.api.model.enums.StatusChamado;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;

import java.util.List;
import java.util.Optional;

public interface ChamadoRepository extends JpaRepository<Chamado, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Chamado> {
    @Query("""
        select c.id from Chamado c where
          (c.triagemStatus='PENDENTE' and c.triagemDisponivelEm<=:agora)
          or (c.triagemStatus='PROCESSANDO' and c.triagemLeaseAte<=:agora)
        order by c.abertoEm,c.id
        """)
    List<Long> buscarTriagensPendentes(@Param("agora") LocalDateTime agora, org.springframework.data.domain.Pageable pagina);

    @Query("""
            select c.id from Chamado c where c.status in :ativos and
            ((c.prioridade = com.cobyte.api.model.enums.Prioridade.CRITICA and c.alertaCriticoEnviadoEm is null)
             or (c.status <> com.cobyte.api.model.enums.StatusChamado.AGUARDANDO_CLIENTE
                   and c.prioridade is not null
                 and c.prazoResolucao > :agora and c.prazoResolucao <= :limite
                 and (c.alertaSlaPrazoNotificado is null or c.alertaSlaPrazoNotificado <> c.prazoResolucao)))
            order by c.id
            """)
    List<Long> buscarAlertasPendentes(@Param("ativos") java.util.Collection<com.cobyte.api.model.enums.StatusChamado> ativos,
                                    @Param("agora") LocalDateTime agora, @Param("limite") LocalDateTime limite,
                                    org.springframework.data.domain.Pageable pageable);
    @Query("select new com.cobyte.api.dto.response.ResumoAvaliacoesResponse(avg(a.notaAvaliacao), count(a)) from Chamado c join c.avaliacao a where c.empresa.id = (select u.empresa.id from Usuario u where u.id = :usuarioId) and (c.responsavel.id = :usuarioId or exists (select t.id from c.tecnicos t where t.id = :usuarioId))")
    com.cobyte.api.dto.response.ResumoAvaliacoesResponse resumirAvaliacoes(@Param("usuarioId") Long usuarioId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Chamado c WHERE c.id = :id")
    Optional<Chamado> findParaAvaliacao(@Param("id") Long id);

    @Query(value = """
            SELECT count(*) AS total,
                count(*) FILTER (WHERE status = 'ABERTO') AS "abertos",
                count(*) FILTER (WHERE status = 'EM_ANALISE') AS "emAnalise",
                count(*) FILTER (WHERE status = 'EM_ATENDIMENTO') AS "emAtendimento",
                count(*) FILTER (WHERE status = 'AGUARDANDO_CLIENTE') AS "aguardandoCliente",
                count(*) FILTER (WHERE status = 'RESOLVIDO') AS "resolvidos",
                count(*) FILTER (WHERE status = 'FECHADO') AS "fechados",
                count(*) FILTER (WHERE resolvido_em > prazo_resolucao) AS "resolvidosForaDoPrazo",
                count(*) FILTER (WHERE prioridade = 'CRITICA'
                    AND status NOT IN ('RESOLVIDO', 'FECHADO', 'CANCELADO')) AS "incidentesCriticos",
                count(*) FILTER (WHERE status NOT IN ('RESOLVIDO', 'FECHADO', 'CANCELADO') AND (
                    (primeira_resposta_em IS NULL AND prazo_primeira_resposta >= CAST(:agora AS timestamp)
                        AND trunc(extract(epoch FROM prazo_primeira_resposta - aberto_em)) > 0
                        AND trunc(extract(epoch FROM CAST(:agora AS timestamp) - aberto_em)) * 100 >=
                            trunc(extract(epoch FROM prazo_primeira_resposta - aberto_em)) * 80)
                    OR (resolvido_em IS NULL AND prazo_resolucao >= CAST(:agora AS timestamp)
                        AND trunc(extract(epoch FROM prazo_resolucao - aberto_em)) > 0
                        AND trunc(extract(epoch FROM CAST(:agora AS timestamp) - aberto_em)) * 100 >=
                            trunc(extract(epoch FROM prazo_resolucao - aberto_em)) * 80)
                )) AS "slasEmRisco"
            FROM chamado
            WHERE empresa_id = :empresaId AND (CAST(:solicitanteId AS bigint) IS NULL OR solicitante_id = CAST(:solicitanteId AS bigint))
            """, nativeQuery = true)
    MetricasResumoRepository resumir(@Param("solicitanteId") Long solicitanteId, @Param("empresaId") Long empresaId,
                                     @Param("agora") LocalDateTime agora);

    @Query("""
            SELECT c.prioridade AS prioridade, count(c) AS quantidade
            FROM Chamado c
            WHERE c.empresa.id = :empresaId AND (:solicitanteId IS NULL OR c.solicitante.id = :solicitanteId)
            GROUP BY c.prioridade
            """)
    List<PrioridadeContagemRepository> contarPorPrioridade(@Param("solicitanteId") Long solicitanteId, @Param("empresaId") Long empresaId);

    @Query("select count(distinct c) from Chamado c left join c.tecnicos t where (c.responsavel.id = :responsavelId or t.id = :responsavelId) and c.empresa.id = :empresaId and c.status not in :encerrados")
    long countByResponsavelIdAndStatusNotIn(@Param("responsavelId") Long responsavelId, @Param("empresaId") Long empresaId,
                                          @Param("encerrados") java.util.Collection<StatusChamado> encerrados);

    @Query("select count(c) > 0 from Chamado c, Usuario u where c.idPublico = :publico and u.id = :usuarioId and u.aprovado = true and c.empresa.id = u.empresa.id")
    boolean destinatarioPermitido(@Param("publico") java.util.UUID publico, @Param("usuarioId") Long usuarioId);
    @Query("select count(c) > 0 from Chamado c, Usuario u where c.idPublico = :publico and lower(u.email) = lower(:email) and u.aprovado = true and c.empresa.id = u.empresa.id")
    boolean destinatarioEmailPermitido(@Param("publico") java.util.UUID publico, @Param("email") String email);
    Optional<Chamado> findByProtocolo(String protocolo);

    @org.springframework.data.jpa.repository.Query("select c.id from Chamado c where c.idPublico = :idPublico")
    Optional<Long> buscarIdInterno(@org.springframework.data.repository.query.Param("idPublico") java.util.UUID idPublico);
    List<Chamado> findBySolicitanteIdOrderByAbertoEmDesc(Long solicitanteId);
    List<Chamado> findBySolicitanteIdAndEmpresaIdOrderByAbertoEmDesc(Long solicitanteId, Long empresaId);
    List<Chamado> findByEmpresaIdOrderByAbertoEmDesc(Long empresaId);
    List<Chamado> findByStatusOrderByAbertoEmDesc(StatusChamado status);
    long countByAbertoEmBetween(java.time.LocalDateTime inicio, java.time.LocalDateTime fim);
}
