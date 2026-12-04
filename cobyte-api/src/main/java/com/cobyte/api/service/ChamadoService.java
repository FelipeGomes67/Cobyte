package com.cobyte.api.service;

import com.cobyte.api.dto.ContextoTriagemEmpresa;
import com.cobyte.api.dto.response.ChamadoResponse;
import com.cobyte.api.exception.ResourceNotFoundException;
import com.cobyte.api.dto.request.AbrirChamadoRequest;
import com.cobyte.api.dto.request.AlterarPrioridadeRequest;
import com.cobyte.api.dto.request.AlterarStatusRequest;
import com.cobyte.api.dto.request.AvaliacaoChamadoRequest;
import com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse;
import com.cobyte.api.model.entity.Chamado;
import com.cobyte.api.model.entity.Avaliacao;
import com.cobyte.api.model.entity.ClassificacaoIa;
import com.cobyte.api.model.entity.HistoricoChamado;
import com.cobyte.api.model.entity.Usuario;
import com.cobyte.api.model.enums.CategoriaChamado;
import com.cobyte.api.model.enums.PerfilUsuario;
import com.cobyte.api.model.enums.Prioridade;
import com.cobyte.api.model.enums.StatusChamado;
import com.cobyte.api.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChamadoService {

    private static final SecureRandom ALEATORIO = new SecureRandom();
    private static final String ALFABETO_PROTOCOLO = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";

    private final ChamadoRepository chamadoRepository;
    private final UsuarioRepository usuarioRepository;
    private final PoliticaSlaService politicaSla;
    private final ClassificacaoIaRepository classificacaoIaRepository;
    private final HistoricoChamadoRepository historicoRepository;
    private final ClassificadorIaService classificador;
    private final AcessoChamadoService acesso;
    private final TransactionTemplate tx;
    private final NotificacaoService notificacoes;
    private final LeituraChamadoService leituras;
    private final AnexoService anexos;
    private final SlaChamadoService sla;
    private final AuditoriaService auditoria;
    private final ResolucaoChamadoService resolucoes;
    private final tools.jackson.databind.ObjectMapper json;

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<ChamadoResponse> filtrar(Long usuarioId, String busca,
                                                                         StatusChamado status, Prioridade prioridade, com.cobyte.api.model.enums.OrigemChamado origem,
                                                                         Long responsavelId, boolean apenasMeus, Long solicitanteId, int page, int size) {
        Usuario u=buscarUsuario(usuarioId);
        acesso.exigirEmpresaVinculada(u);
        org.springframework.data.jpa.domain.Specification<Chamado> spec=(root,q,cb)->{
            var p=new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
            p.add(cb.equal(root.get("empresa").get("id"), u.getEmpresa().getId()));
            if (!acesso.ehSuporte(u)) {
                p.add(cb.equal(root.get("solicitante").get("id"), usuarioId));
                p.add(cb.equal(root.get("empresa").get("id"), u.getEmpresa().getId()));
            }
            else {
                if(solicitanteId!=null) p.add(cb.equal(root.get("solicitante").get("id"),solicitanteId));
                if(apenasMeus) {
                    q.distinct(true);
                    p.add(cb.or(cb.equal(root.get("responsavel").get("id"),usuarioId),
                            cb.equal(root.join("tecnicos", jakarta.persistence.criteria.JoinType.LEFT).get("id"),usuarioId)));
                }
            }
            if(responsavelId!=null) {
                q.distinct(true);
                p.add(cb.or(cb.equal(root.get("responsavel").get("id"),responsavelId),
                        cb.equal(root.join("tecnicos", jakarta.persistence.criteria.JoinType.LEFT).get("id"),responsavelId)));
            }
            if(status!=null) p.add(cb.equal(root.get("status"),status));
            if(prioridade!=null) p.add(cb.equal(root.get("prioridade"),prioridade));
            if(origem!=null) p.add(cb.equal(root.get("origem"),origem));
            if(busca!=null && !busca.isBlank()) {
                String termo=busca.trim().toLowerCase(java.util.Locale.ROOT);
                String like="%"+termo.replace("!","!!").replace("%","!%").replace("_","!_")+"%";
                var texto=cb.or(cb.like(cb.lower(root.get("titulo")),like,'!'),cb.like(cb.lower(root.get("protocolo")),like,'!'));
                try { texto=cb.or(texto,cb.equal(root.get("idPublico"),UUID.fromString(termo))); }
                catch(IllegalArgumentException ignored) { }
                p.add(texto);
            }
            return cb.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        var pagina = chamadoRepository.findAll(spec, org.springframework.data.domain.PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "abertoEm", "id")));
        var classificacoes = buscarClassificacoes(pagina.getContent());
        return pagina.map(c -> ChamadoResponse.from(c, classificacoes.get(c.getId()), leituras.temNova(c.getId(), u)));
    }

    @Transactional
    public ChamadoResponse atribuir(Long id,Long usuarioId,Long tecnicoId) {
        Usuario autor=buscarUsuarioDoSuporte(usuarioId);
        Usuario tecnico=buscarUsuarioDoSuporte(tecnicoId);
        Chamado c=chamadoRepository.findParaAvaliacao(id).orElseThrow(()->new com.cobyte.api.exception.ResourceNotFoundException("Chamado não encontrado"));
        acesso.exigirEdicao(c, autor);
        acesso.exigirLeitura(c, tecnico);
        if(c.getStatus()==StatusChamado.RESOLVIDO || c.getStatus().finalizado())
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Chamado já encerrado");
        registrarHistorico(c,autor,"responsavel",c.getResponsavel()==null?null:c.getResponsavel().getId().toString(),tecnicoId.toString());
        c.adicionarTecnico(tecnico);
        c.setResponsavel(tecnico);
        String detalheAtribuicao = "Chamado atribuído para o responsável " + tecnico.getNome();
        String prazo = c.getPrazoResolucao() != null ? "Prazo estimado de resolução: " + c.getPrazoResolucao().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : null;
        notificacoes.emitir(tecnico, usuarioId, c, "ATRIBUICAO", "Chamado atribuído", detalheAtribuicao, autor.getNome(), prazo);
        return toResponse(c);
    }

    @Transactional(readOnly = true)
    public List<ChamadoResponse> listarDaEmpresa(Long usuarioId, Long empresaId) {
        Usuario usuario = buscarUsuario(usuarioId);
        if (usuario.getPerfil() != PerfilUsuario.CLIENTE || usuario.getEmpresa() == null
                || !usuario.getEmpresa().getId().equals(empresaId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Você só pode consultar chamados da sua empresa.");
        }
        var chamados = chamadoRepository.findByEmpresaIdOrderByAbertoEmDesc(empresaId);
        var classificacoes = buscarClassificacoes(chamados);
        return chamados.stream().map(c -> ChamadoResponse.from(c, classificacoes.get(c.getId()), false)).toList();
    }

    @Transactional
    public ChamadoResponse reabrir(Long id,Long usuarioId) {
        Usuario u=buscarUsuario(usuarioId);
        acesso.exigirEmpresaVinculada(u);
        Chamado c=chamadoRepository.findParaAvaliacao(id).orElseThrow(()->new com.cobyte.api.exception.ResourceNotFoundException("Chamado não encontrado"));
        acesso.exigirEdicao(c,u);
        if(c.getStatus()!=StatusChamado.RESOLVIDO)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Somente chamados resolvidos podem ser reabertos; fechado e cancelado são finais");
        mudarStatus(c,u,StatusChamado.EM_ATENDIMENTO);
        return toResponse(c);
    }

    @Value("${spring.ai.ollama.chat.options.model}")
    private String modeloIa;
    @Value("${cobyte.ia.timeout-ms:60000}") private long timeoutTriagemMs;

    // ---------------------------------------------------------------
    // Abertura
    // ---------------------------------------------------------------

    /** Salva o chamado e agenda sua triagem e cálculo do SLA em segundo plano. */
    public ChamadoResponse abrir(Long solicitanteId, AbrirChamadoRequest req) {
        return abrir(solicitanteId, req, List.of());
    }

    public ChamadoResponse abrir(Long solicitanteId, AbrirChamadoRequest req,
                                 List<org.springframework.web.multipart.MultipartFile> arquivos) {
        return abrir(solicitanteId,req,arquivos,null);
    }

    public ChamadoResponse abrir(Long solicitanteId, AbrirChamadoRequest req,
                                 List<org.springframework.web.multipart.MultipartFile> arquivos,
                                 org.springframework.web.multipart.MultipartFile audio) {
        acesso.exigirEmpresaVinculada(buscarUsuario(solicitanteId));
        if(req.origem()==com.cobyte.api.model.enums.OrigemChamado.VOZ && (audio==null || audio.isEmpty()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Envie o áudio original junto ao chamado por voz");
        if(audio!=null) {
            String nome=audio.getOriginalFilename()==null?"":audio.getOriginalFilename().toLowerCase(java.util.Locale.ROOT);
            if(audio.isEmpty()||!nome.matches(".*\\.(wav|mp3|ogg|m4a|flac)$"))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Áudio original vazio ou em formato inválido");
        }
        if (arquivos == null || arquivos.isEmpty() || arquivos.stream().anyMatch(a -> a == null || a.isEmpty())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "É obrigatório anexar ao menos um documento ou imagem para abrir o chamado.");
        }
        // Falha rápida (sem gastar tempo de IA) se o solicitante não puder abrir chamados.
        exigirSolicitanteCliente(buscarUsuario(solicitanteId));

        // O chamado, as evidências e a tarefa são confirmados juntos. A IA não participa do POST.
        return tx.execute(status -> {
            Long id = criarChamado(solicitanteId, req);
            arquivos.forEach(arquivo -> anexos.enviar(id, solicitanteId, arquivo));
            if (audio != null) anexos.enviarAudio(id, solicitanteId, audio);
            var chamado = chamadoRepository.findById(id).orElseThrow();
            chamado.setTriagemStatus("PENDENTE");
            chamado.setTriagemTentativas(0);
            chamado.setTriagemDisponivelEm(LocalDateTime.now());
            chamado.setTriagemContexto(json.writeValueAsString(ContextoTriagemEmpresa.from(chamado.getEmpresa())));
            return toResponse(chamado);
        });
    }

    private record TrabalhoTriagem(Long id, String token, String titulo, String descricao, String contexto) {}

    /** Uma tarefa por vez por worker; reserva confirmada antes de chamar o Ollama. */
    public boolean processarProximaTriagem() {
        var trabalho = tx.execute(status -> {
            var agora = LocalDateTime.now();
            var ids = chamadoRepository.buscarTriagensPendentes(agora, org.springframework.data.domain.PageRequest.of(0, 1));
            if (ids.isEmpty()) return null;
            var c = chamadoRepository.findParaAvaliacao(ids.get(0)).orElse(null);
            if (c == null || !triagemDisponivel(c, agora)) return null;
            int tentativas = c.getTriagemTentativas() == null ? 0 : c.getTriagemTentativas();
            if (tentativas >= 3) {
                concluirEstadoTriagem(c, "FALHOU");
                return null;
            }
            String token = java.util.UUID.randomUUID().toString();
            c.setTriagemStatus("PROCESSANDO"); c.setTriagemToken(token);
            c.setTriagemTentativas(tentativas + 1);
            c.setTriagemLeaseAte(agora.plusSeconds(Math.max(300, timeoutTriagemMs / 1000 + 60)));
            return new TrabalhoTriagem(c.getId(), token, c.getTitulo(), c.getDescricao(), c.getTriagemContexto());
        });
        if (trabalho == null) return false;
        try {
            var contexto = json.readValue(trabalho.contexto(), ContextoTriagemEmpresa.class);
            // Não há transação/conexão reservada durante a inferência.
            var resultado = classificador.classificar(trabalho.titulo(), trabalho.descricao(), contexto)
                    .or(() -> Optional.of(respostaPadraoIa()));
            tx.executeWithoutResult(status -> {
                var c = chamadoRepository.findParaAvaliacao(trabalho.id()).orElse(null);
                if (c == null || !trabalho.token().equals(c.getTriagemToken())) return;
                // Uma intervenção humana ou outra classificação nunca é sobrescrita por resultado atrasado.
                if (c.getStatus() != StatusChamado.ABERTO || c.getPrioridade() != null || c.getCategoria() != null
                        || classificacaoIaRepository.findByChamadoId(c.getId()).isPresent()) {
                    concluirEstadoTriagem(c, "DISPENSADA");
                    return;
                }
                aplicarClassificacao(c.getId(), resultado, contexto);
                concluirEstadoTriagem(c, "CONCLUIDA");
                if (c.getStatus() != StatusChamado.CANCELADO) {
                    boolean revisao = c.getCategoria() == null || c.getPrioridade() == null
                        || resultado.map(r -> r.justificativa() != null && r.justificativa().contains("[Revisão necessária]")).orElse(true);
                    notificacoes.emitir(c.getSolicitante(), null, c, revisao ? "TRIAGEM_REVISAO" : "TRIAGEM_CONCLUIDA",
                        revisao ? "Triagem concluída com revisão pendente" : "Triagem do chamado concluída",
                        c.getProtocolo() + (revisao
                            ? " · A análise automática terminou. O suporte confirmará as informações pendentes."
                            : " · A categoria, a prioridade e o SLA foram atualizados. Confira os detalhes do atendimento."));
                }
            });
            log.info("Triagem em segundo plano concluída: chamado={}", trabalho.id());
        } catch (RuntimeException erro) {
            log.warn("Falha na tarefa de triagem: chamado={}, tipo={}", trabalho.id(), erro.getClass().getSimpleName());
            tx.executeWithoutResult(status -> {
                var c = chamadoRepository.findParaAvaliacao(trabalho.id()).orElse(null);
                if (c == null || !trabalho.token().equals(c.getTriagemToken())) return;
                if (c.getTriagemTentativas() >= 3) concluirEstadoTriagem(c, "FALHOU");
                else {
                    concluirEstadoTriagem(c, "PENDENTE");
                    c.setTriagemDisponivelEm(LocalDateTime.now().plusSeconds(30L * c.getTriagemTentativas()));
                }
            });
        }
        return true;
    }

    private boolean triagemDisponivel(Chamado c, LocalDateTime agora) {
        return "PENDENTE".equals(c.getTriagemStatus()) && c.getTriagemDisponivelEm() != null && !c.getTriagemDisponivelEm().isAfter(agora)
            || "PROCESSANDO".equals(c.getTriagemStatus()) && c.getTriagemLeaseAte() != null && !c.getTriagemLeaseAte().isAfter(agora);
    }

    private void concluirEstadoTriagem(Chamado c, String estado) {
        auditoria.chamado(c, null, "TRIAGEM_PROCESSAMENTO", "triagemStatus", c.getTriagemStatus(), estado);
        if ("FALHOU".equals(estado) && !"FALHOU".equals(c.getTriagemStatus())) {
            notificacoes.emitir(c.getSolicitante(), null, c, "TRIAGEM_FALHOU",
                "Triagem automática não concluída",
                c.getProtocolo() + " · Seu chamado está salvo e aguarda classificação pelo suporte.");
        }
        c.setTriagemStatus(estado); c.setTriagemToken(null); c.setTriagemLeaseAte(null);
        c.setTriagemContexto(java.util.Set.of("CONCLUIDA", "DISPENSADA", "FALHOU").contains(estado) ? null : c.getTriagemContexto());
    }

    private ClassificacaoIaResultadoReponse respostaPadraoIa() {
        return new ClassificacaoIaResultadoReponse(
                null, null,
                "[Revisão necessária] Triagem indisponível. Categoria e prioridade aguardam análise do suporte."
        );
    }

    // ---------------------------------------------------------------
    // Consultas
    // ---------------------------------------------------------------

    /** CLIENTE: só os próprios (o filtro é ignorado). SUPORTE/ADMIN: todos, com filtro opcional. */
    @Transactional(readOnly = true)
    public List<ChamadoResponse> listar(Long usuarioId, Long solicitanteIdFiltro) {
        Usuario usuario = buscarUsuario(usuarioId);
        acesso.exigirEmpresaVinculada(usuario);

        List<Chamado> chamados;
        if (acesso.ehSuporte(usuario)) {
            chamados = solicitanteIdFiltro != null
                    ? chamadoRepository.findBySolicitanteIdAndEmpresaIdOrderByAbertoEmDesc(solicitanteIdFiltro, usuario.getEmpresa().getId())
                    : chamadoRepository.findByEmpresaIdOrderByAbertoEmDesc(usuario.getEmpresa().getId());
        } else {
            chamados = chamadoRepository.findBySolicitanteIdAndEmpresaIdOrderByAbertoEmDesc(
                    usuario.getId(), usuario.getEmpresa().getId());
        }
        var classificacoes = buscarClassificacoes(chamados);
        return chamados.stream().map(c -> ChamadoResponse.from(c, classificacoes.get(c.getId()), false)).toList();
    }

    @Transactional(readOnly = true)
    public ChamadoResponse buscar(Long chamadoId, Long usuarioId) {
        Chamado chamado = buscarEntidade(chamadoId);
        acesso.exigirLeitura(chamado, buscarUsuario(usuarioId));
        return ChamadoResponse.from(chamado,
                classificacaoIaRepository.findByChamadoId(chamadoId).orElse(null),
                leituras.temNova(chamadoId, buscarUsuario(usuarioId)));
    }

    // ---------------------------------------------------------------
    // Ciclo de vida (suporte)
    // ---------------------------------------------------------------

    @Transactional
    public ChamadoResponse assumir(Long chamadoId, Long usuarioId) {
        Chamado chamado = chamadoRepository.findParaAvaliacao(chamadoId)
                .orElseThrow(() -> new com.cobyte.api.exception.ResourceNotFoundException("Chamado não encontrado"));
        Usuario usuario = buscarUsuarioDoSuporte(usuarioId);
        acesso.exigirLeitura(chamado, usuario);

        if (chamado.getStatus() == StatusChamado.RESOLVIDO || chamado.getStatus().finalizado()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chamado já encerrado");
        }

        if (!chamado.possuiTecnico(usuario.getId())) {
            String anterior = chamado.getResponsavel() != null ? chamado.getResponsavel().getNome() : null;
            chamado.adicionarTecnico(usuario);
            registrarHistorico(chamado, usuario, "tecnicos", anterior, "Técnico adicionado: " + usuario.getNome());
        }

        if (chamado.getStatus() == StatusChamado.ABERTO) {
            mudarStatus(chamado, usuario, StatusChamado.EM_ANALISE);
        } else {
            chamadoRepository.save(chamado);
        }
        return toResponse(chamado);
    }

    @Transactional
    public ChamadoResponse alterarStatus(Long chamadoId, Long usuarioId, AlterarStatusRequest req) {
        Chamado chamado = chamadoRepository.findParaAvaliacao(chamadoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chamado não encontrado"));
        Usuario usuario = buscarUsuario(usuarioId);
        acesso.exigirEdicao(chamado, usuario);
        StatusChamado atual = chamado.getStatus();
        StatusChamado novo = req.novoStatus();
        if (novo == StatusChamado.RESOLVIDO)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Para resolver o chamado, envie a descrição da solução e os arquivos de evidência");
        if (atual.finalizado()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chamado em estado final não pode ser alterado");
        }
        boolean cliente = usuario.getPerfil() == PerfilUsuario.CLIENTE;
        if (cliente && novo != StatusChamado.CANCELADO && novo != StatusChamado.FECHADO) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Clientes da empresa podem cancelar ou confirmar a resolução");
        }
        if (novo == StatusChamado.FECHADO && !cliente) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "O fechamento deve ser confirmado por um cliente da empresa");
        }
        if (atual != novo && !atual.podeIrPara(novo)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Transição inválida: " + atual.codigo() + " -> " + (novo == null ? "" : novo.codigo()));
        }
        if (atual == novo) return toResponse(chamado);
        if (!cliente) {
            Usuario responsavel = chamado.getResponsavel();
            if (responsavel != null && !chamado.possuiTecnico(usuario.getId()) && usuario.getPerfil() != PerfilUsuario.ADMIN) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Somente os técnicos do chamado ou ADMIN podem alterar o status");
            }
            if (responsavel == null) {
                chamado.adicionarTecnico(usuario);
                registrarHistorico(chamado, usuario, "responsavel", null, usuario.getNome());
            }
        }
        String motivo = null;
        if (novo == StatusChamado.CANCELADO) {
            motivo = req.motivoCancelamento() == null ? "" : req.motivoCancelamento().trim();
            if (motivo.length() < 10 || motivo.length() > 4000) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe um relatório de cancelamento entre 10 e 4000 caracteres");
            }
            chamado.setMotivoCancelamento(motivo);
            chamado.setCanceladoEm(LocalDateTime.now());
            chamado.setCanceladoPor(usuario);
        }
        mudarStatus(chamado, usuario, novo, motivo);
        return toResponse(chamado);
    }

    @Transactional
    public ChamadoResponse alterarPrioridade(Long chamadoId, Long usuarioId, AlterarPrioridadeRequest req) {
        Chamado chamado = chamadoRepository.findParaAvaliacao(chamadoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chamado não encontrado"));
        Usuario usuario = buscarUsuarioDoSuporte(usuarioId);
        acesso.exigirLeitura(chamado, usuario);

        if (!chamado.possuiTecnico(usuarioId) && usuario.getPerfil() != PerfilUsuario.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Somente técnicos do chamado podem alterar a prioridade");
        }

        if (chamado.getStatus() != StatusChamado.EM_ANALISE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Prioridade só pode ser alterada em Em Análise");
        }
        Prioridade anterior = chamado.getPrioridade();
        Prioridade nova = req.novaPrioridade();
        if (nova == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A nova prioridade não pode ser nula");
        }

        if (anterior == nova) return toResponse(chamado);

        var prazosAnteriores = AuditoriaService.valores("prazoPrimeiraResposta", chamado.getPrazoPrimeiraResposta(), "prazoResolucao", chamado.getPrazoResolucao());
        chamado.setPrioridade(nova);
        classificacaoIaRepository.findByChamadoId(chamadoId).ifPresent(ia -> ia.setPrioridadeFinal(nova));
        politicaSla.recalcularPrazos(chamado);

        auditoria.registrar(chamado.getEmpresa().getId(), usuario, "PRAZOS_ALTERADOS", "CHAMADO", chamado.getProtocolo(), prazosAnteriores,
                AuditoriaService.valores("prazoPrimeiraResposta", chamado.getPrazoPrimeiraResposta(), "prazoResolucao", chamado.getPrazoResolucao()));

        registrarHistorico(chamado, usuario, "prioridade", anterior != null ? anterior.name() : null, nova.name());
        chamadoRepository.save(chamado);
        String alteracaoPrioridade = "Alteração: " + (anterior != null ? anterior.descricaoFormatada() : "Não definida") + " -> " + nova.descricaoFormatada();
        String prazoPrio = chamado.getPrazoResolucao() != null ? "Novo prazo estimado: " + chamado.getPrazoResolucao().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : null;
        notificacoes.emitir(chamado.getSolicitante(), usuarioId, chamado, "PRIORIDADE", "Prioridade atualizada", alteracaoPrioridade, usuario.getNome(), prazoPrio);
        if (chamado.getResponsavel() != null) {
            notificacoes.emitir(chamado.getResponsavel(), usuarioId, chamado, "PRIORIDADE", "Prioridade atualizada", alteracaoPrioridade, usuario.getNome(), prazoPrio);
        }
        return toResponse(chamado);
    }

    @Transactional
    public ChamadoResponse avaliarChamado(Long id, AvaliacaoChamadoRequest dto, Long usuarioId) {
        return avaliarChamado(id, dto, buscarUsuario(usuarioId));
    }

    @Transactional
    public ChamadoResponse alterarCategoria(Long chamadoId, Long usuarioId,
            com.cobyte.api.dto.request.AlterarCategoriaRequest request) {
        var chamado = chamadoRepository.findParaAvaliacao(chamadoId)
                .orElseThrow(() -> new ResourceNotFoundException("Chamado não encontrado"));
        var usuario = buscarUsuarioDoSuporte(usuarioId);
        if (!chamado.possuiTecnico(usuarioId) && usuario.getPerfil() != PerfilUsuario.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Somente técnicos do chamado podem alterar a categoria");
        }
        if (chamado.getStatus() != StatusChamado.EM_ANALISE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Categoria só pode ser alterada em Em Análise");
        }
        var anterior = chamado.getCategoria();
        boolean outra = "OUTRA".equals(request.novaCategoria());
        String personalizada = outra && request.categoriaPersonalizada() != null
                ? request.categoriaPersonalizada().strip() : null;
        if (outra && (personalizada == null || personalizada.length() < 3 || personalizada.length() > 100)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe uma categoria entre 3 e 100 caracteres");
        }
        CategoriaChamado nova = null;
        if (!outra) {
            try { nova = CategoriaChamado.valueOf(request.novaCategoria()); }
            catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Categoria inválida");
            }
        }
        if (anterior == nova && java.util.Objects.equals(chamado.getCategoriaPersonalizada(), personalizada)) return toResponse(chamado);
        String valorAnterior = chamado.getCategoriaPersonalizada() != null ? chamado.getCategoriaPersonalizada()
                : anterior == null ? null : anterior.name();
        chamado.setCategoria(nova);
        chamado.setCategoriaPersonalizada(personalizada);
        final var categoriaFinal = nova;
        classificacaoIaRepository.findByChamadoId(chamadoId).ifPresent(ia -> ia.setCategoriaFinal(categoriaFinal));
        registrarHistorico(chamado, usuario, "categoria", valorAnterior, "CATEGORIA:" + (outra ? personalizada : nova.name()));
        chamadoRepository.save(chamado);
        return toResponse(chamado);
    }

    /** O bloqueio serializa avaliações concorrentes para impedir sobrescrita da primeira nota. */
    @Transactional
    public ChamadoResponse avaliarChamado(Long id, AvaliacaoChamadoRequest dto, Usuario usuarioAutenticado) {
        Chamado chamado = chamadoRepository.findParaAvaliacao(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chamado não encontrado"));
        acesso.exigirSolicitante(chamado, usuarioAutenticado);
        if (chamado.getStatus() != StatusChamado.RESOLVIDO && chamado.getStatus() != StatusChamado.FECHADO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Somente chamados resolvidos ou fechados podem ser avaliados");
        }
        if (chamado.getAvaliacao() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chamado já avaliado");
        }

        chamado.setAvaliacao(Avaliacao.builder()
                .notaAvaliacao(dto.notaAvaliacao())
                .comentarioAvaliacao(dto.comentarioAvaliacao())
                .avaliadoEm(LocalDateTime.now()).build());
        registrarHistorico(chamado, usuarioAutenticado, "avaliacao", null, dto.notaAvaliacao().toString());
        if (chamado.getStatus() == StatusChamado.RESOLVIDO) {
            mudarStatus(chamado, usuarioAutenticado, StatusChamado.FECHADO);
        }
        chamadoRepository.save(chamado);
        return toResponse(chamado);
    }

    // ---------------------------------------------------------------
    // Internos
    // ---------------------------------------------------------------

    private Long criarChamado(Long solicitanteId, AbrirChamadoRequest req) {
        Usuario solicitante = buscarUsuario(solicitanteId);

        if(req.duracaoAudioSegundos()!=null && (!Double.isFinite(req.duracaoAudioSegundos()) || req.duracaoAudioSegundos()<0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Duração de áudio inválida");

        exigirSolicitanteCliente(solicitante);

        Chamado chamado = chamadoRepository.save(Chamado.builder()
                .protocolo(gerarProtocolo())
                .titulo(req.titulo())
                .descricao(req.descricao())
                .origem(req.origem()!=null ? req.origem() : com.cobyte.api.model.enums.OrigemChamado.TEXTO)
                .duracaoAudioSegundos(req.duracaoAudioSegundos())
                .empresa(solicitante.getEmpresa())
                .solicitante(solicitante)
                .build());

        registrarHistorico(chamado, solicitante, "criacao", null, chamado.getStatus().name());
        notificacoes.emitir(solicitante, null, chamado, "ABERTURA", "Chamado registrado", chamado.getDescricao(), solicitante.getNome(), null);
        return chamado.getId();
    }

    private static String gerarProtocolo() {
        var protocolo = new StringBuilder("COB");
        for (int grupo = 0; grupo < 3; grupo++) {
            protocolo.append('-');
            for (int i = 0; i < 4; i++) {
                protocolo.append(ALFABETO_PROTOCOLO.charAt(ALEATORIO.nextInt(ALFABETO_PROTOCOLO.length())));
            }
        }
        return protocolo.toString();
    }

    private void exigirSolicitanteCliente(Usuario solicitante) {
        if (solicitante.getPerfil() != PerfilUsuario.CLIENTE || solicitante.getEmpresa() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Somente usuários CLIENTE vinculados a uma empresa podem abrir chamados");
        }
    }

    private ChamadoResponse aplicarClassificacao(Long chamadoId, Optional<ClassificacaoIaResultadoReponse> ia,
                                               ContextoTriagemEmpresa contexto) {
        Chamado chamado = chamadoRepository.findParaAvaliacao(chamadoId).orElseThrow();
        if (!chamado.getEmpresa().getId().equals(contexto.empresaId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Empresa do chamado alterada durante a triagem");
        if (chamado.getStatus().finalizado()) return toResponse(chamado);

        if (chamado.getStatus() == StatusChamado.ABERTO && ia.isPresent() && ia.get().foraDoEscopo()
                && ia.get().motivoCancelamento() != null && ia.get().motivoCancelamento().trim().length() >= 10) {
            var resultado = ia.get();
            String motivo = "Cancelado pela IA: " + resultado.motivoCancelamento().trim();
            chamado.setStatus(StatusChamado.CANCELADO);
            chamado.setPrioridade(null);
            chamado.setCategoria(null);
            chamado.setMotivoCancelamento(motivo);
            chamado.setCanceladoEm(LocalDateTime.now());
            chamado.setCanceladoPor(null);
            chamado.setPrazoPrimeiraResposta(null);
            chamado.setPrazoResolucao(null);
            classificacaoIaRepository.save(ClassificacaoIa.builder().chamado(chamado)
                    .justificativa(resultado.justificativa()).modelo(modeloIa)
                    .versaoPrompt(ClassificadorIaService.VERSAO_PROMPT)
                    .versaoContextoEmpresa(contexto.versao()).resumoContextoEmpresa(contexto.resumo()).build());
            historicoRepository.save(HistoricoChamado.builder().chamado(chamado).usuario(null)
                    .valorAnterior(StatusChamado.ABERTO.codigo()).valorNovo(StatusChamado.CANCELADO.codigo())
                    .observacao(motivo).build());
            auditoria.chamado(chamado, null, "CANCELAMENTO_IA", "status",
                    StatusChamado.ABERTO.name(), StatusChamado.CANCELADO.name());
            auditoria.chamado(chamado, null, "CANCELAMENTO_IA", "motivoCancelamento", null, motivo);
            notificacoes.emitir(chamado.getSolicitante(), null, chamado, "TRIAGEM_CANCELADA",
                    "Chamado cancelado pela triagem", motivo);
            return toResponse(chamado);
        }

        // Ausência de evidências permanece pendente, sem classificação ou SLA inventados.
        Prioridade prioridade = ia.map(ClassificacaoIaResultadoReponse::prioridade).filter(java.util.Objects::nonNull).orElse(null);
        CategoriaChamado categoria = ia.map(ClassificacaoIaResultadoReponse::categoria).filter(java.util.Objects::nonNull).orElse(null);

        auditoria.chamado(chamado, null, "TRIAGEM_IA", "prioridade", chamado.getPrioridade(), prioridade);
        auditoria.chamado(chamado, null, "TRIAGEM_IA", "categoria", chamado.getCategoria(), categoria);
        chamado.setPrioridade(prioridade);
        chamado.setCategoria(categoria);

        politicaSla.recalcularPrazos(chamado);
        try {
            atribuirAutomaticamente(chamado);
        } catch (Exception e) {
            log.error("Falha ao atribuir automaticamente o chamado {}: {}", chamado.getProtocolo(), e.getMessage());
        }

        // Auditoria da triagem (justificativa + SLA em minutos). Sem try/catch: se falhar, a transação inteira
        // é revertida e a tarefa durável agenda uma nova tentativa.
        ia.ifPresent(r -> classificacaoIaRepository.save(ClassificacaoIa.builder()
                .chamado(chamado)
                .categoriaSugerida(r.categoria() != null ? r.categoria() : categoria)
                .prioridadeSugerida(r.prioridade() != null ? r.prioridade() : prioridade)
                .justificativa(r.justificativa() != null && !r.justificativa().isBlank()
                        ? r.justificativa() : "Classificação automática padrão.")
                .modelo(modeloIa)
                .versaoPrompt(ClassificadorIaService.VERSAO_PROMPT)
                .versaoContextoEmpresa(contexto.versao()).resumoContextoEmpresa(contexto.resumo())
                .tituloGeradoIa(r.tituloGeradoIa())
                .sintomaObservadoIa(r.resumoTecnicoIa()==null?null:r.resumoTecnicoIa().sintomaObservado())
                .impactoOperacionalIa(r.resumoTecnicoIa()==null?null:r.resumoTecnicoIa().impactoOperacional())
                .slaMetaMinutos(politicaSla.resolver(chamado.getEmpresa().getId(), prioridade).minutosResolucao())
                .build()));

        registrarHistorico(chamado, null, "triagem", null, prioridade == null ? "Prioridade aguardando análise" : prioridade.name());
        // A triagem classifica; o chamado permanece aberto ate o suporte assumir.
        return toResponse(chamado);
    }

    private void atribuirAutomaticamente(Chamado chamado) {
        if (chamado.getResponsavel() != null) return;
        var encerrados = List.of(StatusChamado.RESOLVIDO, StatusChamado.FECHADO, StatusChamado.CANCELADO);
        usuarioRepository.buscarSuportesParaDistribuicao(chamado.getEmpresa().getId()).stream()
                .min(java.util.Comparator.<Usuario>comparingLong(u ->
                                chamadoRepository.countByResponsavelIdAndStatusNotIn(u.getId(), chamado.getEmpresa().getId(), encerrados))
                        .thenComparing(Usuario::getId))
                .ifPresent(suporte -> {
                    chamado.setResponsavel(suporte);
                    registrarHistorico(chamado, null, "responsavel", null, "ATRIBUICAO_AUTOMATICA:" + suporte.getId());
                    try {
                        String detalheAuto = "Você foi selecionado para este atendimento. Confira o relato e inicie a análise quando estiver pronto.";
                        String prazoAuto = chamado.getPrazoResolucao() != null ? "Prazo estimado de resolução: " + chamado.getPrazoResolucao().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : null;
                        notificacoes.emitir(suporte, null, chamado, "ATRIBUICAO", "Novo chamado para você", detalheAuto, "Sistema Cobyte", prazoAuto);
                    } catch (Exception e) {
                        log.error("Falha ao emitir notificação de atribuição automática: {}", e.getMessage());
                    }
                });
    }

    private void mudarStatus(Chamado chamado, Usuario usuario, StatusChamado novo) {
        mudarStatus(chamado, usuario, novo, null);
    }

    @Transactional
    public ChamadoResponse resolver(Long chamadoId, Long usuarioId, com.cobyte.api.dto.request.RegistrarResolucaoRequest request,
                                    List<org.springframework.web.multipart.MultipartFile> arquivos) {
        var tecnico = buscarUsuarioDoSuporte(usuarioId);
        var chamado = chamadoRepository.findParaAvaliacao(chamadoId)
                .orElseThrow(() -> new ResourceNotFoundException("Chamado não encontrado"));
        acesso.exigirEdicao(chamado, tecnico);
        if (chamado.getStatus() != StatusChamado.EM_ATENDIMENTO)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Somente chamados em atendimento podem ser resolvidos");
        FluxoChamado.validarClassificacao(chamado, StatusChamado.RESOLVIDO);
        var evidencia = resolucoes.registrar(chamado, tecnico, request, arquivos);
        mudarStatus(chamado, tecnico, StatusChamado.RESOLVIDO, null, evidencia);
        return toResponse(chamado);
    }

    private void mudarStatus(Chamado chamado, Usuario usuario, StatusChamado novo, String observacao) {
        mudarStatus(chamado, usuario, novo, observacao, null);
    }

    private void mudarStatus(Chamado chamado, Usuario usuario, StatusChamado novo, String observacao,
                             com.cobyte.api.model.entity.EvidenciaResolucao evidencia) {
        if (novo == StatusChamado.RESOLVIDO && (evidencia == null || evidencia.getId() == null
                || !chamado.getId().equals(evidencia.getChamado().getId()) || evidencia.getAnexos().isEmpty()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A resolução exige descrição e arquivos de evidência");
        FluxoChamado.validarClassificacao(chamado, novo);
        if (!chamado.getStatus().podeIrPara(novo)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Transição de status não permitida");
        }
        StatusChamado anterior = chamado.getStatus();
        var antesSla = AuditoriaService.valores("prazoPrimeiraResposta", chamado.getPrazoPrimeiraResposta(),
                "prazoResolucao", chamado.getPrazoResolucao(), "prioridade", chamado.getPrioridade(), "categoria", chamado.getCategoria());
        sla.aoAlterarStatus(chamado, usuario, novo);
        chamado.setStatus(novo);

        if (novo == StatusChamado.RESOLVIDO) {
            chamado.setResolvidoEm(LocalDateTime.now());
        } else if ((anterior == StatusChamado.RESOLVIDO || anterior == StatusChamado.FECHADO) && novo == StatusChamado.EM_ATENDIMENTO) {
            chamado.setResolvidoEm(null); // chamado reaberto
        }
        historicoRepository.save(HistoricoChamado.builder().chamado(chamado).usuario(usuario)
                .valorAnterior(anterior.codigo()).valorNovo(novo.codigo()).observacao(observacao).build());
        auditoria.chamado(chamado, usuario, "STATUS_ALTERADO", "status", anterior.name(), novo.name());
        auditoria.registrar(chamado.getEmpresa().getId(), usuario, "PRAZOS_CLASSIFICACAO_ALTERADOS", "CHAMADO", chamado.getProtocolo(), antesSla,
                AuditoriaService.valores("prazoPrimeiraResposta", chamado.getPrazoPrimeiraResposta(),
                        "prazoResolucao", chamado.getPrazoResolucao(), "prioridade", chamado.getPrioridade(), "categoria", chamado.getCategoria()));
        if (observacao != null) auditoria.chamado(chamado, usuario, "CANCELAMENTO", "motivoCancelamento", null, observacao);
        String alteracao = "Alteração: " + anterior.descricaoFormatada() + " -> " + novo.descricaoFormatada();
        String prazo = chamado.getPrazoResolucao() != null ? "Prazo estimado de resolução: " + chamado.getPrazoResolucao().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) : null;
        String autorNome = usuario != null ? usuario.getNome() : "Sistema Cobyte";
        Long autorId = usuario != null ? usuario.getId() : null;

        notificacoes.emitir(chamado.getSolicitante(), autorId, chamado, "STATUS", "Status atualizado", alteracao, autorNome, prazo);
        if (chamado.getResponsavel() != null)
            notificacoes.emitir(chamado.getResponsavel(), autorId, chamado, "STATUS", "Status atualizado", alteracao, autorNome, prazo);
        else
            notificacoes.emitirParaSuportes(autorId, chamado, "STATUS", "Status atualizado", alteracao, autorNome, prazo);
    }

    private Chamado buscarEntidade(Long id) {
        return chamadoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chamado não encontrado"));
    }

    private Usuario buscarUsuario(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado"));
    }

    private Usuario buscarUsuarioDoSuporte(Long usuarioId) {
        Usuario usuario = buscarUsuario(usuarioId);
        acesso.exigirEmpresaVinculada(usuario);
        if (usuario.getPerfil() != PerfilUsuario.SUPORTE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Somente SUPORTE pode executar esta ação");
        }
        return usuario;
    }

    private java.util.Map<Long, ClassificacaoIa> buscarClassificacoes(List<Chamado> chamados) {
        if (chamados.isEmpty()) return java.util.Map.of();
        return classificacaoIaRepository.findByChamadoIdIn(chamados.stream().map(Chamado::getId).toList())
                .stream().collect(java.util.stream.Collectors.toMap(ia -> ia.getChamado().getId(), ia -> ia));
    }

    private ChamadoResponse toResponse(Chamado chamado) {
        return ChamadoResponse.from(chamado,
                classificacaoIaRepository.findByChamadoId(chamado.getId()).orElse(null), false);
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
