package com.cobyte.api.service;

import com.cobyte.api.dto.response.AnexoResponse;
import com.cobyte.api.exception.ResourceNotFoundException;
import com.cobyte.api.model.entity.Anexo;
import com.cobyte.api.model.entity.Chamado;
import com.cobyte.api.model.entity.Usuario;
import com.cobyte.api.repository.AnexoRepository;
import com.cobyte.api.repository.ChamadoRepository;
import com.cobyte.api.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnexoService {
    private final AnexoRepository anexoRepository;
    private final ChamadoRepository chamadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AcessoChamadoService acesso;
    private final ArmazenamentoService armazenamento;
    private final com.cobyte.api.repository.MensagemRepository mensagens;

    public record Download(Resource recurso, String nomeArquivo, long tamanhoBytes) {}

    @Transactional
    public AnexoResponse enviar(Long chamadoId, Long usuarioId, MultipartFile arquivo) {
        return enviarValidado(chamadoId, usuarioId, arquivo, false, null);
    }

    @Transactional
    public AnexoResponse enviarAudio(Long chamadoId, Long usuarioId, MultipartFile arquivo) {
        return enviarValidado(chamadoId, usuarioId, arquivo, true, null);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public AnexoResponse enviarResolucao(com.cobyte.api.model.entity.EvidenciaResolucao resolucao, Long usuarioId, MultipartFile arquivo) {
        if (!resolucao.getTecnico().getId().equals(usuarioId))
            throw new org.springframework.security.access.AccessDeniedException("A evidência exige o técnico autor");
        return enviarValidado(resolucao.getChamado().getId(), usuarioId, arquivo, false, resolucao);
    }

    private AnexoResponse enviarValidado(Long chamadoId, Long usuarioId, MultipartFile arquivo, boolean somenteAudio,
                                         com.cobyte.api.model.entity.EvidenciaResolucao resolucao) {
        Chamado chamado = buscarChamado(chamadoId);
        Usuario usuario = buscarUsuario(usuarioId);
        acesso.exigirEdicao(chamado, usuario);
        var salvo = somenteAudio ? armazenamento.salvarAudio(chamadoId, arquivo) : armazenamento.salvar(chamadoId, arquivo);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) limpar(chamadoId, salvo.caminhoArquivo());
                }
            });
        }
        try {
            Anexo anexo = anexoRepository.saveAndFlush(Anexo.builder().chamado(chamado).usuario(usuario).resolucao(resolucao)
                    .nomeArquivo(salvo.nomeArquivo()).tipoConteudo(salvo.tipoConteudo())
                    .caminhoArquivo(salvo.caminhoArquivo()).tamanhoBytes(salvo.tamanhoBytes()).build());
            if (resolucao != null) resolucao.getAnexos().add(anexo);
            return AnexoResponse.from(anexo);
        } catch (RuntimeException ex) {
            limpar(chamadoId, salvo.caminhoArquivo());
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<AnexoResponse> listar(Long chamadoId, Long usuarioId) {
        Usuario usuario = buscarUsuario(usuarioId);
        acesso.exigirLeitura(buscarChamado(chamadoId), usuario);
        var itens = acesso.ehSuporte(usuario)
                ? anexoRepository.findByChamadoIdOrderByEnviadoEmAscIdAsc(chamadoId)
                : anexoRepository.listarPublicos(chamadoId);
        return itens.stream()
                .map(AnexoResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public Download baixar(Long anexoId, Long usuarioId) {
        Anexo anexo = anexoRepository.findById(anexoId)
                .orElseThrow(() -> new ResourceNotFoundException("Anexo não encontrado"));
        Usuario usuario = buscarUsuario(usuarioId);
        acesso.exigirLeitura(anexo.getChamado(), usuario);
        if (!acesso.ehSuporte(usuario) && mensagens.existsByAnexoIdAndVisivelApenasSuporteTrue(anexoId)) {
            throw new ResourceNotFoundException("Anexo não encontrado");
        }
        return new Download(armazenamento.carregar(anexo.getChamado().getId(), anexo.getCaminhoArquivo()),
                anexo.getNomeArquivo(), anexo.getTamanhoBytes());
    }

    private Chamado buscarChamado(Long id) {
        return chamadoRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Chamado não encontrado"));
    }

    private Usuario buscarUsuario(Long id) {
        return usuarioRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
    }

    private void limpar(Long chamadoId, String caminho) {
        try { armazenamento.excluir(chamadoId, caminho); }
        catch (RuntimeException ex) { log.error("Falha ao limpar upload sem registro do chamado {}", chamadoId, ex); }
    }
}
