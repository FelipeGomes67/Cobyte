package com.cobyte.api.service;

import com.cobyte.api.exception.ResourceNotFoundException;
import com.cobyte.api.repository.ChamadoRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExclusaoChamadoService {
    private final ChamadoRepository chamados;
    private final EntityManager em;
    private final FileStorageService arquivos;
    private final EscopoEmpresaService escopo;
    private final AuditoriaService auditoria;
    private final com.cobyte.api.repository.UsuarioRepository usuarios;

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public java.util.List<String> excluir(UUID publico, Long usuarioId) {
        var avisos = new java.util.ArrayList<String>();
        Long id = chamados.buscarIdInterno(publico)
                .orElseThrow(() -> new ResourceNotFoundException("Chamado não encontrado"));
        var chamado = chamados.findParaAvaliacao(id)
                .orElseThrow(() -> new ResourceNotFoundException("Chamado não encontrado"));
        if (!escopo.empresaId(usuarioId).equals(chamado.getEmpresa().getId()))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN, "Acesso negado a outra empresa");
        auditoria.registrar(chamado.getEmpresa().getId(), usuarios.findById(usuarioId).orElseThrow(), "CHAMADO_EXCLUIDO",
                "CHAMADO", chamado.getProtocolo(), AuditoriaService.valores("titulo", chamado.getTitulo(),
                        "status", chamado.getStatus().name(), "idPublico", chamado.getIdPublico().toString()), null);
        // Mensagens referenciam anexos: as tabelas filhas devem ser excluídas nesta ordem.
        for (String entidade : java.util.List.of("Notificacao", "LeituraChamado", "Mensagem",
                "HistoricoChamado", "PausaSla", "ClassificacaoIa", "Anexo", "EvidenciaResolucao")) {
            em.createQuery("delete from " + entidade + " e where e.chamado.id = :id")
                    .setParameter("id", id).executeUpdate();
        }
        em.createQuery("delete from ArquivoCompartilhado a where a.chave like :prefixo")
                .setParameter("prefixo", "anexos/" + id + "/%").executeUpdate();
        // O cascade existente remove a avaliação; o ORM também remove chamado_tecnico.
        // Bulk deletes não atualizam entidades já carregadas (como as resoluções recém-consultadas).
        // Descarrega o contexto antes de remover o pai, evitando referências pendentes a filhos apagados.
        em.flush();
        em.clear();
        em.remove(em.getReference(com.cobyte.api.model.entity.Chamado.class, id));
        em.flush();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try { arquivos.excluirDiretorioChamado(id); }
                catch (RuntimeException erro) {
                    log.error("Chamado {} excluído; falha ao limpar arquivos locais. Requer limpeza no servidor.", id, erro);
                    avisos.add("Os registros foram excluídos, mas a limpeza dos arquivos locais falhou. Solicite a limpeza no servidor.");
                }
            }
        });
        return avisos;
    }
}
