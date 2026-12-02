package com.cobyte.api.service;

import com.cobyte.api.dto.request.CriarAdministradorInicialRequest;
import com.cobyte.api.dto.response.UsuarioResponse;
import com.cobyte.api.exception.ResourceNotFoundException;
import com.cobyte.api.model.entity.Usuario;
import com.cobyte.api.model.enums.PerfilUsuario;
import com.cobyte.api.repository.EmpresaRepository;
import com.cobyte.api.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class SuperAdminService {
    private final EmpresaRepository empresas;
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;

    @Transactional
    public UsuarioResponse criarAdministradorInicial(Long empresaId, CriarAdministradorInicialRequest request) {
        var empresa = empresas.buscarParaAdministracao(empresaId)
                .orElseThrow(() -> new ResourceNotFoundException("Empresa não encontrada"));
        if (!empresa.isAtiva()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Empresa inativa");
        if (usuarios.existsByEmpresaIdAndPerfil(empresaId, PerfilUsuario.ADMIN))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Empresa já possui administrador");
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (usuarios.findByEmailIgnoreCase(email).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "E-mail já cadastrado");
        if (request.senha().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Senha deve ter até 72 bytes UTF-8");
        return UsuarioResponse.from(usuarios.saveAndFlush(Usuario.builder()
                .nome(request.nome().trim()).email(email).senhaHash(encoder.encode(request.senha()))
                .perfil(PerfilUsuario.ADMIN).empresa(empresa).aprovado(true).build()));
    }
}
