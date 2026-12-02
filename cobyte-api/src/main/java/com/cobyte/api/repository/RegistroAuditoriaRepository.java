package com.cobyte.api.repository;

import com.cobyte.api.model.entity.RegistroAuditoria;
import org.springframework.data.jpa.repository.*;

public interface RegistroAuditoriaRepository extends JpaRepository<RegistroAuditoria, Long>, JpaSpecificationExecutor<RegistroAuditoria> {}
