package com.cobyte.api.service;

import com.cobyte.api.dto.request.RegistrarResolucaoRequest;
import com.cobyte.api.dto.response.*;
import com.cobyte.api.model.entity.*;
import com.cobyte.api.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;
import java.util.*;

@Service @RequiredArgsConstructor
public class ResolucaoChamadoService {
    private final EvidenciaResolucaoRepository resolucoes;
    private final ChamadoRepository chamados;
    private final UsuarioRepository usuarios;
    private final AnexoService anexos;
    private final AcessoChamadoService acesso;
    private final AuditoriaService auditoria;

    @Transactional(propagation = Propagation.MANDATORY)
    @PreAuthorize("hasRole('SUPORTE')")
    public EvidenciaResolucao registrar(Chamado chamado, Usuario tecnico, RegistrarResolucaoRequest request, List<MultipartFile> arquivos) {
        acesso.exigirEdicao(chamado, tecnico);
        String texto = request == null || request.descricao() == null ? "" : request.descricao().strip();
        if (texto.length() < 10 || texto.length() > 4000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Descreva a solução entre 10 e 4000 caracteres");
        if (arquivos == null || arquivos.isEmpty() || arquivos.size() > 10 || arquivos.stream().anyMatch(a -> a == null || a.isEmpty()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie de 1 a 10 arquivos novos como evidência da resolução");
        long total = 0;
        for (var arquivo : arquivos) {
            if (arquivo.getSize() > 10 * 1024 * 1024L)
                throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Cada arquivo deve ter até 10 MB");
            total += arquivo.getSize();
        }
        if (total > 10 * 1024 * 1024L)
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "As evidências de resolução devem somar até 10 MB");
        var evidencia = resolucoes.saveAndFlush(EvidenciaResolucao.builder().chamado(chamado).tecnico(tecnico).descricao(texto).build());
        for (var arquivo : arquivos) anexos.enviarResolucao(evidencia, tecnico.getId(), arquivo);
        auditoria.registrar(chamado.getEmpresa().getId(), tecnico, "RESOLUCAO_REGISTRADA", "CHAMADO", chamado.getProtocolo(), null,
                AuditoriaService.valores("resolucaoId", evidencia.getId(), "descricaoSolucao", texto,
                        "anexos", evidencia.getAnexos().stream().map(a -> a.getId()).toList()));
        return evidencia;
    }

    @Transactional(readOnly = true)
    public PaginaResponse<EvidenciaResolucaoResponse> listar(Long chamadoId, Long usuarioId, int page) {
        var chamado = chamados.findById(chamadoId).orElseThrow(() -> new com.cobyte.api.exception.ResourceNotFoundException("Chamado não encontrado"));
        acesso.exigirLeitura(chamado, usuarios.findById(usuarioId).orElseThrow());
        var pagina = resolucoes.findByChamadoIdOrderByRegistradoEmDescIdDesc(chamadoId, org.springframework.data.domain.PageRequest.of(Math.max(0, page), 20));
        if (!pagina.isEmpty()) resolucoes.carregarAnexos(pagina.map(e -> e.getId()).getContent());
        return PaginaResponse.from(pagina.map(EvidenciaResolucaoResponse::from));
    }
}
