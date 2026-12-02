package com.cobyte.api.repository;

import com.cobyte.api.model.entity.Empresa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EmpresaRepository extends JpaRepository<Empresa, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Empresa> {
    java.util.List<Empresa> findByAtivaTrueOrderByNomeAsc();
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select e from Empresa e where e.id = :id")
    Optional<Empresa> buscarParaAdministracao(@org.springframework.data.repository.query.Param("id") Long id);
    @org.springframework.data.jpa.repository.Query("select e from Empresa e where e.ativa = true and replace(replace(replace(upper(e.cnpj), '.', ''), '/', ''), '-', '') = :cnpj")
    Optional<Empresa> buscarAtivaPorCnpj(@org.springframework.data.repository.query.Param("cnpj") String cnpj);
    Optional<Empresa> findByCnpj(String cnpj);
}