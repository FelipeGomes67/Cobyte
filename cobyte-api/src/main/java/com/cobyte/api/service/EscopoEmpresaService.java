package com.cobyte.api.service;

import com.cobyte.api.model.entity.Usuario;
import com.cobyte.api.model.enums.PerfilUsuario;
import com.cobyte.api.repository.UsuarioRepository;
import com.cobyte.api.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EscopoEmpresaService {
    private final UsuarioRepository usuarios;

    public Long empresaId(Long usuarioId) {
        return empresaId(usuarios.findById(usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado")));
    }

    public Long empresaId(Usuario usuario) {
        if (usuario == null || usuario.getPerfil() == PerfilUsuario.SUPER_ADMIN || usuario.getEmpresa() == null)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Operação exige vínculo com empresa");
        return usuario.getEmpresa().getId();
    }

    public void exigirUsuarioDaEmpresa(Usuario alvo, Long operadorId) {
        if (!empresaId(operadorId).equals(empresaId(alvo)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso negado a outra empresa");
    }
}
