package com.cobyte.api.repository;

import com.cobyte.api.model.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "empresa")
    @org.springframework.data.jpa.repository.Query("""
            select u from Usuario u where u.empresa.id = :empresaId and (:perfil is null or u.perfil = :perfil)
            and (:busca = '' or lower(u.nome) like lower(concat('%', :busca, '%'))
                 or lower(u.email) like lower(concat('%', :busca, '%')))
            order by case
                when u.perfil = com.cobyte.api.model.enums.PerfilUsuario.ADMIN then 0
                when u.perfil = com.cobyte.api.model.enums.PerfilUsuario.SUPORTE then 1
                when u.perfil = com.cobyte.api.model.enums.PerfilUsuario.CLIENTE then 2
                else 3 end, lower(u.nome), u.id
            """)
    org.springframework.data.domain.Page<Usuario> listarAdministracao(
            @org.springframework.data.repository.query.Param("busca") String busca,
            @org.springframework.data.repository.query.Param("perfil") com.cobyte.api.model.enums.PerfilUsuario perfil,
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId,
            org.springframework.data.domain.Pageable pageable);
    java.util.List<Usuario> findTop20ByEmpresaIdAndIdGreaterThanAndFotoPerfilIsNotNullOrderByIdAsc(Long empresaId, Long id);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "empresa")
    @org.springframework.data.jpa.repository.Query("""
            select u from Usuario u where u.empresa.id = :empresaId and u.perfil = com.cobyte.api.model.enums.PerfilUsuario.CLIENTE
              and (:busca = '' or lower(u.nome) like lower(concat('%', :busca, '%'))
                   or lower(u.email) like lower(concat('%', :busca, '%')))
            """)
    org.springframework.data.domain.Page<Usuario> listarClientes(
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId,
            @org.springframework.data.repository.query.Param("busca") String busca,
            org.springframework.data.domain.Pageable pageable);
    // Ordem única de bloqueio: serializa a distribuição de aberturas concorrentes.
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from Usuario u where u.perfil = com.cobyte.api.model.enums.PerfilUsuario.SUPORTE and u.empresa.id = :empresaId and u.aprovado = true order by u.id")
    java.util.List<Usuario> buscarSuportesParaDistribuicao(@org.springframework.data.repository.query.Param("empresaId") Long empresaId);

    java.util.List<Usuario> findByPerfilAndEmpresaIdAndAprovadoFalseOrderByIdDesc(com.cobyte.api.model.enums.PerfilUsuario perfil, Long empresaId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> buscarParaAprovacao(@org.springframework.data.repository.query.Param("id") Long id);

    Optional<Usuario> findByEmail(String email);
    Optional<Usuario> findByEmailIgnoreCase(String email);
    @org.springframework.data.jpa.repository.Query("select u.id from Usuario u where lower(u.email) = lower(:email)")
    Optional<Long> buscarIdPorEmail(@org.springframework.data.repository.query.Param("email") String email);
    boolean existsByEmail(String email);
    @org.springframework.data.jpa.repository.Query("""
            select distinct u.empresa.id from Usuario u where u.empresa.id in :empresaIds
              and u.perfil = com.cobyte.api.model.enums.PerfilUsuario.ADMIN
            """)
    java.util.Set<Long> buscarEmpresasComAdministrador(
            @org.springframework.data.repository.query.Param("empresaIds") java.util.Collection<Long> empresaIds);
    boolean existsByEmpresaIdAndPerfil(Long empresaId, com.cobyte.api.model.enums.PerfilUsuario perfil);
    java.util.List<Usuario> findByPerfilAndEmpresaIdAndAprovadoTrue(com.cobyte.api.model.enums.PerfilUsuario perfil, Long empresaId);
    java.util.List<Usuario> findByPerfil(com.cobyte.api.model.enums.PerfilUsuario perfil);
}
