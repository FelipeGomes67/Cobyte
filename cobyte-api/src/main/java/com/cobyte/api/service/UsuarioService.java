package com.cobyte.api.service;

import com.cobyte.api.dto.response.UsuarioResponse;
import com.cobyte.api.exception.ResourceNotFoundException;
import com.cobyte.api.model.enums.PerfilUsuario;
import com.cobyte.api.repository.EmpresaRepository;
import com.cobyte.api.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UsuarioService {
    private final UsuarioRepository usuarios;
    private final EmpresaRepository empresas;
    private final NotificacaoService notificacoes;
    private final EscopoEmpresaService escopo;

    @Transactional
    public UsuarioResponse atualizarAdministracao(Long id, Long administradorId,
            com.cobyte.api.dto.request.AtualizarUsuarioAdminRequest request) {
        var usuario = usuarios.buscarParaAprovacao(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
        escopo.exigirUsuarioDaEmpresa(usuario, administradorId);
        if (!escopo.empresaId(administradorId).equals(request.empresaId()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Não é permitido transferir usuários entre empresas");
        if (usuario.getPerfil() == PerfilUsuario.SUPER_ADMIN || request.perfil() == PerfilUsuario.SUPER_ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "O papel SUPER_ADMIN não pode ser alterado pela administração de empresa");
        }
        if (id.equals(administradorId) && request.perfil() != PerfilUsuario.ADMIN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Você não pode remover seu próprio acesso de administrador");
        }
        if (request.empresaId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empresa obrigatória para ADMIN, SUPORTE e CLIENTE");
        }
        com.cobyte.api.model.entity.Empresa empresa = null;
        if (request.empresaId() != null) {
            empresa = empresas.findById(request.empresaId())
                    .orElseThrow(() -> new ResourceNotFoundException("Empresa não encontrada"));
            if (!empresa.isAtiva()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empresa inativa");
            }
        }
        if (usuario.getPerfil() != request.perfil() || usuario.getEmpresa() == null
                || !usuario.getEmpresa().getId().equals(request.empresaId())) usuario.revogarSessoes();
        usuario.setPerfil(request.perfil());
        usuario.setEmpresa(empresa);
        return UsuarioResponse.from(usuarios.save(usuario));
    }

    @Transactional(readOnly = true)
    public List<UsuarioResponse> pendentes(Long operadorId) {
        return usuarios.findByPerfilAndEmpresaIdAndAprovadoFalseOrderByIdDesc(PerfilUsuario.CLIENTE, escopo.empresaId(operadorId))
                .stream().map(UsuarioResponse::from).toList();
    }

    @Transactional
    public UsuarioResponse aprovar(Long id, Long empresaId, Long operadorId) {
        var usuario = usuarios.buscarParaAprovacao(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
        escopo.exigirUsuarioDaEmpresa(usuario, operadorId);
        if (usuario.getPerfil() != PerfilUsuario.CLIENTE || usuario.isAprovado()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Usuário não está pendente de aprovação");
        }
        if (usuario.getEmpresa() == null || (empresaId != null && !usuario.getEmpresa().getId().equals(empresaId))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A aprovação não pode alterar a empresa do cadastro");
        }
        var empresa = empresas.findById(usuario.getEmpresa().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Empresa não encontrada"));
        if (!empresa.isAtiva()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empresa inativa");
        }
        usuario.setAprovado(true);
        usuario.revogarSessoes();
        var salvo = usuarios.save(usuario);
        notificacoes.emitirAprovacaoCadastro(salvo, empresa.getNome());
        return UsuarioResponse.from(salvo);
    }
}
