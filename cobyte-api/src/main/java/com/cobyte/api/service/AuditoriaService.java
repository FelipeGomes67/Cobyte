package com.cobyte.api.service;

import com.cobyte.api.model.entity.*;
import com.cobyte.api.model.enums.PerfilUsuario;
import com.cobyte.api.repository.RegistroAuditoriaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.*;

@Service @RequiredArgsConstructor
public class AuditoriaService {
    private final RegistroAuditoriaRepository registros;
    private final ObjectMapper json;

    /** Mesma transação da alteração; falhar na auditoria também desfaz a alteração. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(Long empresaId, Usuario autor, String acao, String entidade, String referencia,
                          Map<String, Object> antes, Map<String, Object> depois) {
        if (empresaId == null || autor != null && (autor.getPerfil() == PerfilUsuario.SUPER_ADMIN
                || autor.getEmpresa() == null || !empresaId.equals(autor.getEmpresa().getId())))
            throw new org.springframework.security.access.AccessDeniedException("Auditoria exige o mesmo vínculo empresarial");
        if (Objects.equals(antes, depois)) return;
        registros.save(RegistroAuditoria.builder().empresaId(empresaId).autorId(autor == null ? null : autor.getId())
                .autorNome(autor == null ? "Sistema Cobyte" : autor.getNome())
                .autorPerfil(autor == null ? "SISTEMA" : autor.getPerfil().name())
                .acao(acao).entidade(entidade).referencia(referencia)
                .antes(json.writeValueAsString(antes)).depois(json.writeValueAsString(depois))
                .ocorridoEm(LocalDateTime.now()).build());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void chamado(Chamado c, Usuario autor, String acao, String campo, Object antes, Object depois) {
        registrar(c.getEmpresa().getId(), autor, acao, "CHAMADO", c.getProtocolo(), valores(campo, antes), valores(campo, depois));
    }

    /** Apenas campos explicitamente permitidos; nunca serializa entidades, senhas ou tokens. */
    public static Map<String, Object> valores(Object... pares) {
        Map<String, Object> dados = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) dados.put((String) pares[i], pares[i + 1]);
        return dados;
    }

    public static Map<String, Object> usuario(Usuario u) {
        return valores("nome", u.getNome(), "perfil", u.getPerfil().name(), "acessoLiberado", u.isAprovado());
    }
}
