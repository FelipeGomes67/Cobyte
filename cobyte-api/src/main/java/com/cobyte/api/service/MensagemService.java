package com.cobyte.api.service;

import com.cobyte.api.dto.request.CriarMensagemRequest;
import com.cobyte.api.exception.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import com.cobyte.api.dto.response.MensagemResponse;
import com.cobyte.api.model.entity.Chamado;
import com.cobyte.api.model.entity.HistoricoChamado;
import com.cobyte.api.model.entity.Mensagem;
import com.cobyte.api.model.entity.Usuario;
import com.cobyte.api.model.enums.StatusChamado;
import com.cobyte.api.model.enums.TipoMensagem;
import com.cobyte.api.repository.ChamadoRepository;
import com.cobyte.api.repository.AnexoRepository;
import com.cobyte.api.model.entity.Anexo;
import com.cobyte.api.repository.HistoricoChamadoRepository;
import com.cobyte.api.repository.MensagemRepository;
import com.cobyte.api.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MensagemService {

    private final MensagemRepository mensagemRepository;
    private final ChamadoRepository chamadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final HistoricoChamadoRepository historicoRepository;
    private final AuditoriaService auditoria;
    private final AcessoChamadoService acesso;
    private final AnexoRepository anexoRepository;
    private final NotificacaoService notificacoes;
    private final SlaChamadoService sla;

    @Transactional
    public MensagemResponse enviar(Long chamadoId, Long usuarioId, CriarMensagemRequest req) {
        return enviar(chamadoId, usuarioId, req, TipoMensagem.TEXTO);
    }

    @Transactional
    public MensagemResponse enviarTranscricao(Long chamadoId, Long usuarioId, CriarMensagemRequest req) {
        return enviar(chamadoId, usuarioId, req, TipoMensagem.AUDIO);
    }

    private MensagemResponse enviar(Long chamadoId, Long usuarioId, CriarMensagemRequest req, TipoMensagem tipo) {
        Chamado chamado = buscarChamado(chamadoId);
        Usuario autor = buscarUsuario(usuarioId);
        acesso.exigirEdicao(chamado, autor);

        if (req.conteudo() == null || req.conteudo().trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "O texto da mensagem é obrigatório");
        }

        if (chamado.getStatus() == StatusChamado.RESOLVIDO || chamado.getStatus().finalizado()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chamado encerrado não aceita novas mensagens");
        }

        boolean ehSuporte = acesso.ehSuporte(autor);
        if (ehSuporte && !chamado.possuiTecnico(autor.getId())) {
            throw new AccessDeniedException("Participe do atendimento antes de enviar mensagens neste chamado");
        }
        boolean visivel = !req.visivelApenasSuporte();

        if (!ehSuporte && !visivel) {
            throw new AccessDeniedException(
                    "Somente o suporte pode criar notas internas");
        }

        Anexo anexo = null;
        if (req.anexoId() != null) {
            anexo = anexoRepository.findById(req.anexoId())
                    .orElseThrow(() -> new ResourceNotFoundException("Anexo não encontrado"));
            acesso.exigirLeitura(anexo.getChamado(), autor);
            if (!anexo.getChamado().getId().equals(chamadoId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Anexo deve pertencer ao mesmo chamado da mensagem");
            }
            if (visivel && mensagemRepository.existsByAnexoIdAndVisivelApenasSuporteTrue(anexo.getId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Anexo vinculado a uma nota interna");
            }
        }

        Mensagem mensagem = mensagemRepository.save(Mensagem.builder()
                .chamado(chamado)
                .usuario(autor)
                .anexo(anexo)
                .tipo(tipo)
                .conteudo(req.conteudo())
                .visivelApenasSuporte(!visivel)
                .build());
        auditoria.registrar(chamado.getEmpresa().getId(), autor, "MENSAGEM_CRIADA", "CHAMADO", chamado.getProtocolo(), null,
                AuditoriaService.valores("mensagemId", mensagem.getId(), "notaInterna", !visivel, "tipo", tipo));

        // Primeira resposta do suporte ao cliente: alimenta o SLA
        if (ehSuporte && visivel && chamado.getPrimeiraRespostaEm() == null) {
            sla.registrarPrimeiraResposta(chamado, LocalDateTime.now());
            registrarHistorico(chamado, autor, "primeiraRespostaEm", null,
                    chamado.getPrimeiraRespostaEm().toString());
        }

        // Cliente respondeu enquanto o suporte aguardava: o chamado volta para atendimento
        if (!ehSuporte && chamado.getStatus() == StatusChamado.AGUARDANDO_CLIENTE) {
            var prazosAnteriores = AuditoriaService.valores("prazoResolucao", chamado.getPrazoResolucao(), "prazoPrimeiraResposta", chamado.getPrazoPrimeiraResposta());
            FluxoChamado.validarClassificacao(chamado, StatusChamado.EM_ATENDIMENTO);
            registrarHistorico(chamado, autor, "status",
                    StatusChamado.AGUARDANDO_CLIENTE.codigo(), StatusChamado.EM_ATENDIMENTO.codigo());
            sla.aoAlterarStatus(chamado, autor, StatusChamado.EM_ATENDIMENTO);
            chamado.setStatus(StatusChamado.EM_ATENDIMENTO);
            auditoria.registrar(chamado.getEmpresa().getId(), autor, "PRAZOS_ALTERADOS", "CHAMADO", chamado.getProtocolo(), prazosAnteriores,
                    AuditoriaService.valores("prazoResolucao", chamado.getPrazoResolucao(), "prazoPrimeiraResposta", chamado.getPrazoPrimeiraResposta()));
            String alteracao = "Alteração: Aguardando solicitante -> Em atendimento";
            if (chamado.getResponsavel() != null)
                notificacoes.emitir(chamado.getResponsavel(), usuarioId, chamado, "STATUS", "Status atualizado", alteracao, autor.getNome(), null);
            else
                notificacoes.emitirParaSuportes(usuarioId, chamado, "STATUS", "Status atualizado", alteracao, autor.getNome(), null);
        }

        String tituloMsg = !visivel ? "Nova nota interna" : ehSuporte ? "Nova mensagem do suporte" : "Nova mensagem do cliente";
        String textoMsg = req.conteudo() != null && !req.conteudo().isBlank() ? req.conteudo().trim() : "(Anexo)";

        if (ehSuporte && visivel) {
            notificacoes.emitir(chamado.getSolicitante(), usuarioId, chamado, "MENSAGEM", tituloMsg, textoMsg, autor.getNome(), null);
        } else if (chamado.getResponsavel() != null) {
            notificacoes.emitir(chamado.getResponsavel(), usuarioId, chamado, "MENSAGEM", tituloMsg, textoMsg, autor.getNome(), null);
        } else {
            notificacoes.emitirParaSuportes(usuarioId, chamado, "MENSAGEM", tituloMsg, textoMsg, autor.getNome(), null);
        }
        return MensagemResponse.from(mensagem);
    }

    @Transactional(readOnly = true)
    public List<MensagemResponse> listar(Long chamadoId, Long usuarioId) {
        Chamado chamado = chamadoRepository.findById(chamadoId)
                .orElseThrow(() -> new ResourceNotFoundException("Chamado não encontrado"));
        Usuario usuario = buscarUsuario(usuarioId);
        acesso.exigirLeitura(chamado, usuario);

        List<Mensagem> mensagens = acesso.ehSuporte(usuario)
                ? mensagemRepository.findByChamadoIdOrderByCriadoEmAscIdAsc(chamadoId)
                : mensagemRepository.findByChamadoIdAndVisivelApenasSuporteFalseOrderByCriadoEmAscIdAsc(chamadoId);

        return mensagens.stream().map(MensagemResponse::from).toList();
    }

    // ---------------------------------------------------------------

    private Chamado buscarChamado(Long id) {
        return chamadoRepository.findParaAvaliacao(id)
                .orElseThrow(() -> new ResourceNotFoundException( "Chamado não encontrado"));
    }

    private Usuario buscarUsuario(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException( "Usuário não encontrado"));
    }

    private void registrarHistorico(Chamado chamado, Usuario usuario, String campo, String anterior, String novo) {
        auditoria.chamado(chamado, usuario, "CHAMADO_ALTERADO", campo, anterior, novo);
        historicoRepository.save(HistoricoChamado.builder()
                .chamado(chamado)
                .usuario(usuario)
                .valorAnterior(anterior)
                .valorNovo(novo)
                .build());
    }
}

