package com.cobyte.api.service;
import com.cobyte.api.dto.ContextoTriagemEmpresa;
import com.cobyte.api.dto.response.*;
import com.cobyte.api.model.entity.*;
import com.cobyte.api.model.enums.*;
import com.cobyte.api.repository.*;
import com.cobyte.api.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.LocalDateTime;
@Service @RequiredArgsConstructor
public class TriagemService {
    private final ChamadoRepository chamados;
    private final ClassificacaoIaRepository classificacoes;
    private final PoliticaSlaService politicaSla;
    private final ClassificadorIaService classificador;
    private final TransactionTemplate tx;
    private final UsuarioRepository usuarios;
    private final AcessoChamadoService acesso;
    private final AuditoriaService auditoria;
    @Value("${spring.ai.ollama.chat.options.model}") private String modelo;
    public TriagemResponse buscar(Long id, Long usuarioId) {
        return tx.execute(s -> {
            acesso.exigirLeitura(buscarChamado(id), usuarios.findById(usuarioId).orElseThrow());
            return TriagemResponse.from(classificacoes.findByChamadoId(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Classificação não encontrada")));
        });
    }
    public TriagemResponse reclassificar(Long id, Long usuarioId) {
        var entrada = tx.execute(s -> {
            var chamado = buscarChamado(id);
            validar(chamado, usuarioId);
            return new EntradaTriagem(chamado.getTitulo(), chamado.getDescricao(), ContextoTriagemEmpresa.from(chamado.getEmpresa()));
        });
        var r=classificador.classificar(entrada.titulo(), entrada.descricao(), entrada.contexto())
                .orElseThrow(()->new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"IA indisponível ou resposta inválida; sugestões anteriores preservadas"));
        return tx.execute(s->{
            var c=chamados.findParaAvaliacao(id).orElseThrow(()->new ResourceNotFoundException("Chamado não encontrado"));
            validar(c, usuarioId);
            if (!c.getEmpresa().getId().equals(entrada.contexto().empresaId()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Empresa do chamado alterada durante a triagem");
            var ia=classificacoes.findByChamadoId(id).orElseGet(()->ClassificacaoIa.builder().chamado(c).build());
            var antes = AuditoriaService.valores("categoria", c.getCategoria(), "prioridade", c.getPrioridade(),
                    "prazoResolucao", c.getPrazoResolucao(), "prazoPrimeiraResposta", c.getPrazoPrimeiraResposta(),
                    "categoriaSugerida", ia.getCategoriaSugerida(), "prioridadeSugerida", ia.getPrioridadeSugerida(), "justificativa", ia.getJustificativa());
            // Atualiza a classificação do chamado se não possuía categoria ou se usava triagem de fallback inicial
            boolean eraFallback = ia.getJustificativa() != null && (
                    ia.getJustificativa().contains("Triagem padrão aplicada") ||
                    ia.getJustificativa().contains("[Emergência]") || ia.getJustificativa().contains("[Padrão]") ||
                    ia.getJustificativa().contains("triagem de emergência") ||
                    ia.getJustificativa().contains("indisponibilidade/falha")
            );

            ia.setTituloGeradoIa(r.tituloGeradoIa()); ia.setCategoriaSugerida(r.categoria()); ia.setPrioridadeSugerida(r.prioridade());
            ia.setSintomaObservadoIa(r.resumoTecnicoIa()==null?null:r.resumoTecnicoIa().sintomaObservado());
            ia.setImpactoOperacionalIa(r.resumoTecnicoIa()==null?null:r.resumoTecnicoIa().impactoOperacional());
            ia.setJustificativa(r.justificativa()); ia.setModelo(modelo); ia.setClassificadaEm(LocalDateTime.now());
            ia.setVersaoPrompt(ClassificadorIaService.VERSAO_PROMPT);
            ia.setVersaoContextoEmpresa(entrada.contexto().versao());
            ia.setResumoContextoEmpresa(entrada.contexto().resumo());
            if (c.getStatus() == StatusChamado.EM_ANALISE && ia.getPrioridadeFinal() == null && ia.getCategoriaFinal() == null
                    && (c.getCategoriaPersonalizada() == null && (c.getCategoria() == null || eraFallback))) {
                c.setCategoria(r.categoria());
                c.setPrioridade(r.prioridade());
                politicaSla.recalcularPrazos(c);
            }
            // Uma retriagem confirmada invalida a inferência inicial ainda em execução.
            if (c.getTriagemStatus() != null) {
                c.setTriagemStatus("DISPENSADA"); c.setTriagemToken(null);
                c.setTriagemLeaseAte(null); c.setTriagemContexto(null);
            }
            ia.setTecnicoSugerido(null);
            ia.setSlaMetaMinutos(politicaSla.resolver(c.getEmpresa().getId(), r.prioridade()).minutosResolucao());
            auditoria.registrar(c.getEmpresa().getId(), usuarios.findById(usuarioId).orElseThrow(), "RETRIAGEM_IA", "CHAMADO", c.getProtocolo(), antes,
                    AuditoriaService.valores("categoria", c.getCategoria(), "prioridade", c.getPrioridade(),
                            "prazoResolucao", c.getPrazoResolucao(), "prazoPrimeiraResposta", c.getPrazoPrimeiraResposta(),
                            "categoriaSugerida", ia.getCategoriaSugerida(), "prioridadeSugerida", ia.getPrioridadeSugerida(), "justificativa", ia.getJustificativa()));
            return TriagemResponse.from(classificacoes.save(ia));
        });
    }
    private record EntradaTriagem(String titulo, String descricao, ContextoTriagemEmpresa contexto) {}

    private Chamado buscarChamado(Long id) { return chamados.findById(id).orElseThrow(()->new ResourceNotFoundException("Chamado não encontrado")); }
    private void validar(Chamado c, Long usuarioId) {
        var usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
        if (!acesso.ehSuporte(usuario)) throw new org.springframework.security.access.AccessDeniedException("Acesso negado");
        acesso.exigirEdicao(c, usuario);
        if(c.getStatus()==StatusChamado.RESOLVIDO || c.getStatus().finalizado())
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Chamado encerrado não pode ser triado novamente");
    }
}
