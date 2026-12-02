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
    private final org.springframework.security.crypto.password.PasswordEncoder encoder;
    private final AuditoriaService auditoria;

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public UsuarioResponse criarNaEmpresa(Long administradorId, com.cobyte.api.dto.request.CriarUsuarioEmpresaRequest request) {
        exigirPapelGerenciavel(request.perfil());
        var empresa = empresas.buscarParaAdministracao(escopo.empresaId(administradorId)).orElseThrow();
        if (!empresa.isAtiva()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Empresa inativa");
        String email = request.email().trim().toLowerCase(java.util.Locale.ROOT);
        if (usuarios.findByEmailIgnoreCase(email).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "E-mail já cadastrado");
        if (request.senha().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Senha deve ter até 72 bytes UTF-8");
        var salvo = usuarios.saveAndFlush(com.cobyte.api.model.entity.Usuario.builder()
                .nome(request.nome().trim()).email(email).senhaHash(encoder.encode(request.senha()))
                .perfil(request.perfil()).empresa(empresa).aprovado(true).build());
        auditar(administradorId, salvo, "USUARIO_CRIADO", null);
        return UsuarioResponse.from(salvo);
    }

    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public UsuarioResponse alterarAcesso(Long id, Long administradorId, boolean ativo) {
        var usuario = usuarios.buscarParaAprovacao(id).orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
        escopo.exigirUsuarioDaEmpresa(usuario, administradorId);
        exigirPapelGerenciavel(usuario.getPerfil());
        var antes = AuditoriaService.usuario(usuario);
        if (usuario.isAprovado() != ativo) usuario.revogarSessoes();
        usuario.setAprovado(ativo);
        auditar(administradorId, usuario, ativo ? "ACESSO_LIBERADO" : "ACESSO_BLOQUEADO", antes);
        return UsuarioResponse.from(usuarios.save(usuario));
    }

    private void exigirPapelGerenciavel(PerfilUsuario perfil) {
        if (perfil != PerfilUsuario.CLIENTE && perfil != PerfilUsuario.SUPORTE)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "ADMIN gerencia somente CLIENTE e SUPORTE");
    }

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
        if (!id.equals(administradorId) || request.perfil() != PerfilUsuario.ADMIN) {
            exigirPapelGerenciavel(usuario.getPerfil());
            exigirPapelGerenciavel(request.perfil());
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
        var antes = AuditoriaService.usuario(usuario);
        if (usuario.getPerfil() != request.perfil() || usuario.getEmpresa() == null
                || !usuario.getEmpresa().getId().equals(request.empresaId())) usuario.revogarSessoes();
        usuario.setPerfil(request.perfil());
        usuario.setEmpresa(empresa);
        auditar(administradorId, usuario, "PERFIL_ALTERADO", antes);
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
        var antes = AuditoriaService.usuario(usuario);
        usuario.setAprovado(true);
        usuario.revogarSessoes();
        var salvo = usuarios.save(usuario);
        auditar(operadorId, salvo, "USUARIO_APROVADO", antes);
        notificacoes.emitirAprovacaoCadastro(salvo, empresa.getNome());
        return UsuarioResponse.from(salvo);
    }

    private void auditar(Long operadorId, com.cobyte.api.model.entity.Usuario alvo, String acao, java.util.Map<String, Object> antes) {
        auditoria.registrar(alvo.getEmpresa().getId(), usuarios.findById(operadorId).orElseThrow(), acao,
                "USUARIO", alvo.getId().toString(), antes, AuditoriaService.usuario(alvo));
    }
}
