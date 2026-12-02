package com.cobyte.api.repository;

import com.cobyte.api.model.entity.EvidenciaResolucao;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface EvidenciaResolucaoRepository extends JpaRepository<EvidenciaResolucao, Long> {
    @EntityGraph(attributePaths = {"tecnico", "chamado"})
    Page<EvidenciaResolucao> findByChamadoIdOrderByRegistradoEmDescIdDesc(Long chamadoId, Pageable pagina);
    // Busca de coleção separada da paginação, para não paginar em memória nem fazer N+1.
    @Query("select distinct e from EvidenciaResolucao e left join fetch e.anexos a left join fetch a.usuario where e.id in :ids")
    List<EvidenciaResolucao> carregarAnexos(@Param("ids") List<Long> ids);
}
