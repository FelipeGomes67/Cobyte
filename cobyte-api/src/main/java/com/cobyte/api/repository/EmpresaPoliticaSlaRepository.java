package com.cobyte.api.repository;

import com.cobyte.api.model.entity.EmpresaPoliticaSla;
import com.cobyte.api.model.enums.Prioridade;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface EmpresaPoliticaSlaRepository extends JpaRepository<EmpresaPoliticaSla, Long> {
    Optional<EmpresaPoliticaSla> findByEmpresaIdAndPrioridade(Long empresaId, Prioridade prioridade);
}
