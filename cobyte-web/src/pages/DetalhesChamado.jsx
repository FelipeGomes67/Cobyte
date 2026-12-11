import ConfirmDialog from '../components/common/ConfirmDialog';
import EstadoConteudo from '../components/common/EstadoConteudo';
import AvaliacaoAtendimento from '../components/ticket/AvaliacaoAtendimento';
import AvatarUsuario from '../components/layout/AvatarUsuario';
import ChamadoBadge from '../components/ticket/ChamadoBadge';
import PreviaAnexo from '../components/ticket/PreviaAnexo';
import ModalResolucao from '../components/ticket/ModalResolucao';
import SecaoResolucoes from '../components/ticket/SecaoResolucoes';
import { useState, useEffect, useRef } from 'react';
import { acompanharConversa, mesclarAtualizacaoConversa } from '../utils/atualizacaoConversa';
import { criarControleDetalheChamado } from '../utils/controleDetalheChamado';
import { useLocation, useNavigate, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  CircleCheck,
  Sparkles,
  Download,
  Image,
  FileText,
  Volume2,
  File,
  RotateCcw,
  AlertTriangle,
  LockKeyhole,
} from 'lucide-react';
import { useAutenticacao } from '../hooks/useAuth';
import { EVENTO_NOTIFICACOES } from '../services/notificacaoService';
import {
  obterChamadoPorId,
  obterAtualizacaoConversa,
  baixarArquivoAnexo,
  enviarMensagem,
  marcarMensagensLidas,
  reabrirChamado,
  alterarStatus,
  alterarPrioridade,
  alterarCategoria,
  assumirChamado,
} from '../services/ticketService';
import SelectStatus from '../components/layout/SelectStatus';
import '../css/DetalhesChamado.css';

const codigosStatus = {
  Aberto: 'ABERTO',
  'Em análise': 'EM_ANALISE',
  'Em andamento': 'EM_ATENDIMENTO',
  'Em atendimento': 'EM_ATENDIMENTO',
  'Aguardando cliente': 'AGUARDANDO_SOLICITANTE',
  'Aguardando solicitante': 'AGUARDANDO_SOLICITANTE',
  Cancelado: 'CANCELADO',
  Resolvido: 'RESOLVIDO',
  Fechado: 'FECHADO',
};

const nomesStatus = {
  ABERTO: 'Aberto',
  EM_ANALISE: 'Em análise',
  EM_ATENDIMENTO: 'Em atendimento',
  AGUARDANDO_SOLICITANTE: 'Aguardando solicitante',
  AGUARDANDO_CLIENTE: 'Aguardando solicitante',
  CANCELADO: 'Cancelado',
  RESOLVIDO: 'Resolvido',
  FECHADO: 'Fechado',
};

function formatarData(dataIso) {
  if (!dataIso) return '-';
  try {
    const data = new Date(dataIso);
    if (Number.isNaN(data.getTime())) return '-';
    return data.toLocaleDateString('pt-BR', {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    });
  } catch {
    return String(dataIso);
  }
}

function formatarDataHoraMensagem(valor) {
  if (!valor) return 'Data não informada';
  const data = new Date(valor);
  if (Number.isNaN(data.getTime())) return 'Data não informada';
  return `${data.toLocaleDateString('pt-BR')} às ${data.toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })}`;
}

function calcularTempoRestanteSla(prazoResolucao, slaViolado, slaTempoRestanteFormatado) {
  if (slaTempoRestanteFormatado) {
    const ehAtrasado = Boolean(
      slaViolado ||
      slaTempoRestanteFormatado.toLowerCase().includes('atras') ||
      slaTempoRestanteFormatado.toLowerCase().includes('exced') ||
      slaTempoRestanteFormatado.toLowerCase().includes('violad')
    );
    return {
      texto: slaTempoRestanteFormatado,
      excedido: ehAtrasado,
    };
  }

  if (!prazoResolucao) {
    return { texto: 'Sem SLA', excedido: false };
  }

  const agora = Date.now();
  const limite = new Date(prazoResolucao).getTime();
  if (Number.isNaN(limite)) {
    return { texto: 'Não definido', excedido: false };
  }

  const diffMs = limite - agora;
  if (diffMs <= 0 || slaViolado) {
    const atrasoMin = Math.abs(Math.round(diffMs / 60000));
    const horas = Math.floor(atrasoMin / 60);
    const min = atrasoMin % 60;
    return {
      texto: horas > 0 ? `Excedido em ${horas}h ${min}m` : `Excedido em ${min}m`,
      excedido: true,
    };
  }

  const restantesMin = Math.round(diffMs / 60000);
  const horas = Math.floor(restantesMin / 60);
  const min = restantesMin % 60;
  return {
    texto: horas > 0 ? `${horas}h ${min}m restantes` : `${min}m restantes`,
    excedido: false,
  };
}

function PainelIa({ chamado }) {
  const { usuario } = useAutenticacao();
  if (!['SUPORTE', 'ADMIN'].includes(usuario?.perfil)) return null;
  const classificacao = chamado?.classificacaoIa || {};
  const tituloSugerido = chamado?.tituloGeradoIa?.trim() || classificacao.tituloGeradoIa?.trim();
  const justificativa = chamado?.justificativaIa || classificacao.justificativa;
  const resumo = chamado?.resumoTecnicoIa || classificacao.resumoTecnicoIa || {};
  const sintoma = resumo.sintomaObservado?.trim() || chamado?.sintomaObservadoIa?.trim() || 'Sintoma técnico não disponível. Consulte o relato original.';
  const impacto = resumo.impactoOperacional?.trim() || chamado?.impactoOperacionalIa?.trim() || 'Impacto ainda não confirmado pelo solicitante.';

  const temDadosIa = Boolean(tituloSugerido || justificativa || resumo.sintomaObservado || resumo.impactoOperacional);

  if (['PENDENTE', 'PROCESSANDO'].includes(chamado?.triagemStatus)) {
    return <div className="history-ia-card" role="status" aria-live="polite">
      <div className="history-ia-header"><Sparkles size={18} /><strong>Triagem em processamento</strong></div>
      <p className="ia-justificativa">Seu chamado já foi registrado. A IA está analisando o relato e os dados serão atualizados aqui automaticamente. Você pode sair desta tela sem interromper a análise.</p>
    </div>;
  }
  if (chamado?.triagemStatus === 'FALHOU') {
    return <div className="history-ia-card fallback" role="status"><strong>Triagem automática não concluída</strong>
      <p>O chamado está salvo e aguarda a classificação pelo suporte. A equipe poderá confirmar a categoria, a prioridade e o SLA durante a análise.</p></div>;
  }
  if (!temDadosIa) {
    return (
      <div className="history-ia-card fallback">
        <div className="history-ia-header">
          <Sparkles size={14} />
          <strong>Triagem por IA</strong>
        </div>
        <p className="ia-justificativa">Resumo técnico não disponível para este chamado. Consulte a descrição original para avaliar o sintoma e confirmar o impacto.</p>
      </div>
    );
  }

  return (
    <div className="history-ia-card">
      <div className="history-ia-header">
        <Sparkles size={15} />
        <strong>Resumo técnico da triagem</strong>
      </div>

      {justificativa?.includes('[Revisão necessária]') && <div role="status" className="ia-revisao-aviso">
        <strong>Triagem pendente de confirmação</strong>
        <p>Há informações não confirmadas. Consulte a justificativa abaixo e complemente o relato; os campos sem evidências ficam a definir.</p>
      </div>}
      {tituloSugerido && (
        <div className="ia-item-secao">
          <span className="ia-label">Título Técnico Sugerido:</span>
          <p className="ia-titulo-sugerido">{tituloSugerido}</p>
        </div>
      )}

      {justificativa && (
        <div className="ia-item-secao">
          <span className="ia-label">Classificação & SLA (Justificativa):</span>
          <p className="ia-justificativa">{justificativa}</p>
        </div>
      )}

      <div className="ia-resumo-destaques">
        <div className="ia-resumo-topico">
          <span className="ia-topico-badge">Sintoma observado</span>
          <p>{sintoma}</p>
        </div>
        <div className="ia-resumo-topico">
          <span className="ia-topico-badge">Impacto operacional</span>
          <p>{impacto}</p>
        </div>
      </div>
    </div>
  );
}

function SecaoAnexos({ anexos }) {
  const [anexosAbertos, definirAnexosAbertos] = useState([]);
  function alternarPrevia(id) {
    definirAnexosAbertos(atuais => atuais.includes(id)
      ? atuais.filter(aberto => aberto !== id)
      : [...atuais, id]);
  }
  const [baixando, setBaixando] = useState(null);
  const [erroDownload, setErroDownload] = useState('');
  async function baixar(anexo) {
    setBaixando(anexo.id); setErroDownload('');
    try { await baixarArquivoAnexo(anexo.id, anexo.nomeArquivo); }
    catch (erro) { setErroDownload(erro.message); }
    finally { setBaixando(null); }
  }
  const lista = Array.isArray(anexos) ? anexos : [];
  return (
    <div className="history-evidences">
      <div className="evidence-header">
        <h4>Evidências ({lista.length})</h4>
      </div>
      {erroDownload && <p role="alert" className="mensagem-erro-conversa">{erroDownload}</p>}
      {lista.length > 0 ? (
        <div className="evidence-list">
          {lista.map((anexo, idx) => {
            const ehImagem = anexo.tipoMime?.startsWith('image/') || /\.(png|jpe?g|gif|webp|svg)$/i.test(anexo.nomeArquivo);
            const permitePrevia = /^(image\/(png|jpeg|gif|webp|bmp|avif))$/i.test(anexo.tipoMime || '') || /\.(png|jpe?g|gif|webp|bmp|avif)$/i.test(anexo.nomeArquivo || '');
            const ehAudio = anexo.tipoMime?.startsWith('audio/') || /\.(wav|mp3|ogg|oga|m4a|flac|aac|weba|webm|opus)$/i.test(anexo.nomeArquivo);
            const ehPdf = anexo.tipoMime?.includes('pdf') || /\.pdf$/i.test(anexo.nomeArquivo);
            const ehTexto = anexo.tipoMime?.split(';')[0] === 'text/plain' || /\.txt$/i.test(anexo.nomeArquivo);
            const tipoPrevia = ehAudio ? 'audio' : ehPdf ? 'pdf' : ehTexto ? 'texto' : permitePrevia ? 'imagem' : null;
            const nomePrevia = ehAudio ? 'áudio' : ehPdf ? 'PDF' : ehTexto ? 'texto' : 'imagem';
            const previaAberta = anexosAbertos.includes(anexo.id);

            const Icone = ehImagem ? Image : ehAudio ? Volume2 : ehPdf ? FileText : File;
            const tamanhoFormatado = (() => {
              const b = anexo.tamanhoBytes;
              if (b == null || b === 0) return '';
              if (b < 1024) return '< 1 KB';
              if (b < 1024 * 1024) return `${(b / 1024).toFixed(0)} KB`;
              return `${(b / (1024 * 1024)).toFixed(1)} MB`;
            })();

            return (
              <div key={anexo.id ?? idx} className="evidence-entry">
                <div className="evidence-item">
                <div className="evidence-info">
                  <Icone size={15} className="icone-anexo" />
                  <span className="evidence-text" title={anexo.nomeArquivo}>
                    {anexo.nomeArquivo}
                  </span>
                  {tamanhoFormatado && <span className="evidence-size">{tamanhoFormatado}</span>}
                </div>
                <div className="evidence-actions">
                {tipoPrevia && (
                  <button type="button" className="secondary-button small-button"
                    aria-expanded={previaAberta}
                    aria-label={`${previaAberta ? 'Ocultar' : ehAudio ? 'Ouvir' : 'Exibir'} ${nomePrevia}: ${anexo.nomeArquivo}`}
                    onClick={() => alternarPrevia(anexo.id)}>
                    {ehAudio ? <Volume2 size={12} /> : ehPdf || ehTexto ? <FileText size={12} /> : <Image size={12} />}
                    {`${previaAberta ? 'Ocultar' : ehAudio ? 'Ouvir' : 'Exibir'} ${nomePrevia}`}
                  </button>
                )}
                <button
                  type="button"
                  className="secondary-button small-button"
                  disabled={baixando !== null}
                  onClick={() => baixar(anexo)}
                  title={`Baixar ${anexo.nomeArquivo}`}
                >
                  <Download size={12} /> {baixando === anexo.id ? 'Baixando...' : 'Baixar'}
                </button>
                </div>
                </div>
                {tipoPrevia && previaAberta && <PreviaAnexo key={`${anexo.id}-${tipoPrevia}`} anexo={anexo} tipo={tipoPrevia} />}
              </div>
            );
          })}
        </div>
      ) : (
        <p className="evidence-empty">Nenhum anexo enviado neste chamado.</p>
      )}
    </div>
  );
}

function SecaoConversa({ chamado, onNovaMensagem, onReabrir, reabrindo }) {
  const { usuario } = useAutenticacao();
  const somenteLeitura = usuario?.perfil === 'ADMIN';
  const clienteLogado = usuario?.perfil === 'CLIENTE' || usuario?.role === 'client';
  const solicitanteId = chamado.solicitanteId ?? chamado.ownerId ?? chamado.solicitante?.id;
  const suporteSemParticipacao = usuario?.perfil === 'SUPORTE'
    && !(chamado.tecnicos || []).some(tecnico => String(tecnico.id) === String(usuario.id))
    && String(chamado.responsavelId ?? chamado.responsavel?.id ?? '') !== String(usuario.id);
  const descricaoPropria = solicitanteId != null && usuario?.id != null
    && String(solicitanteId) === String(usuario.id);
  const mensagens = Array.isArray(chamado.historico) && chamado.historico.length > 0
    ? chamado.historico
    : Array.isArray(chamado.historicoMensagens) && chamado.historicoMensagens.length > 0
    ? chamado.historicoMensagens
    : [];

  const [texto, setTexto] = useState('');
  const [notaInterna, setNotaInterna] = useState(false);
  const podeEnviarNotaInterna = usuario?.perfil === 'SUPORTE';
  const [enviando, setEnviando] = useState(false);
  const [erroEnvio, setErroEnvio] = useState('');
  const [erroLeitura, setErroLeitura] = useState('');
  const ultimaMensagemCarregada = Math.max(0, ...mensagens.map(m => Number(m.id)).filter(Number.isSafeInteger));
  const fimConversaRef = useRef(null);

  useEffect(() => {
    if (somenteLeitura || !chamado.id || !ultimaMensagemCarregada) return;
    let ativo = true;
    let emCurso = false;
    let confirmada = false;
    const controle = new AbortController();
    async function confirmarLeitura() {
      if (document.hidden || emCurso || confirmada || !ativo) return;
      emCurso = true;
      try {
        await marcarMensagensLidas(chamado.id, ultimaMensagemCarregada, controle.signal);
        if (ativo) { confirmada = true; setErroLeitura(''); }
      } catch {
        if (ativo) setErroLeitura('Não foi possível confirmar a leitura das mensagens. Tente novamente ao voltar para esta aba.');
      } finally { emCurso = false; }
    }
    confirmarLeitura();
    window.addEventListener('focus', confirmarLeitura);
    document.addEventListener('visibilitychange', confirmarLeitura);
    return () => {
      ativo = false;
      controle.abort();
      window.removeEventListener('focus', confirmarLeitura);
      document.removeEventListener('visibilitychange', confirmarLeitura);
    };
  }, [chamado.id, ultimaMensagemCarregada, somenteLeitura]);

  const chamadoEncerrado = chamado?.status === 'Resolvido' || chamado?.status === 'Fechado' || chamado?.status === 'Cancelado'
    || chamado?.statusRaw === 'RESOLVIDO' || chamado?.statusRaw === 'FECHADO' || chamado?.statusRaw === 'CANCELADO';

  const dataAbertura = formatarData(chamado.dataCriacao || chamado.abertoEm);

  const rolarParaOFim = () => {
    fimConversaRef.current?.scrollIntoView({ behavior: 'smooth' });
  };

  useEffect(() => {
    rolarParaOFim();
  }, [mensagens.length]);

  async function handleEnviar(evento) {
    if (evento) evento.preventDefault();
    if (somenteLeitura || enviando || !texto.trim()) return;

    if (suporteSemParticipacao) {
      setErroEnvio('Participe do atendimento antes de enviar mensagens neste chamado.');
      return;
    }
    if (chamadoEncerrado) {
      setErroEnvio('Chamados encerrados não aceitam novas mensagens.');
      return;
    }

    setEnviando(true);
    setErroEnvio('');

    const textoParaEnviar = texto.trim();
    try {
      const novaMensagem = await enviarMensagem(chamado.id, textoParaEnviar, {
        visivelApenasSuporte: podeEnviarNotaInterna && notaInterna,
      });
      setTexto('');
      setNotaInterna(false);
      if (onNovaMensagem) {
        onNovaMensagem(novaMensagem);
      }
      setTimeout(rolarParaOFim, 50);
    } catch (err) {
      setErroEnvio(err.message || 'Não foi possível enviar a mensagem.');
    } finally {
      setEnviando(false);
    }
  }

  function handleKeyDown(evento) {
    if (evento.key === 'Enter' && !evento.shiftKey) {
      evento.preventDefault();
      handleEnviar();
    }
  }

  return (
    <div className="history-conversation">
      {erroLeitura && <p role="status" className="mensagem-erro-conversa">{erroLeitura}</p>}
      <div className="history-conversation-header">
        <span className="conversation-pill">Conversa</span>
        <span className="conversation-date">{dataAbertura}</span>
      </div>

      <div className={`history-message-row ${clienteLogado || descricaoPropria ? "message-sent" : "message-received"}`}>
        <AvatarUsuario user={descricaoPropria ? usuario : {
          nome: chamado.solicitanteNome || 'Solicitante',
          fotoPerfil: chamado.solicitanteId ? '/api/usuarios/' + chamado.solicitanteId + '/foto' : null,
        }} />
        <div className="history-message-card customer-message">
          <header className="message-header">
            <strong>{descricaoPropria ? 'Você' : chamado.solicitanteNome || 'Solicitante'} <span>· Cliente</span></strong>
            <time dateTime={chamado.dataCriacao || chamado.abertoEm}>{formatarDataHoraMensagem(chamado.dataCriacao || chamado.abertoEm)}</time>
          </header>
          <p>{chamado.descricao || chamado.description}</p>
        </div>
      </div>

      {mensagens.map((msg, index) => {
        const autorId = msg.autorId ?? msg.usuarioId;
        const propria = autorId != null && usuario?.id != null && String(autorId) === String(usuario.id);
        const nome = msg.autorNome || msg.autor || msg.usuario || 'Usuário';
        const perfil = { CLIENTE: 'Cliente', SUPORTE: 'Suporte', ADMIN: 'Administrador' }[msg.autorPerfil || msg.perfilUsuario]
          || (msg.ehSuporte ? 'Suporte' : 'Cliente');
        const mesmoLado = propria || (clienteLogado && perfil === 'Cliente');
        const data = msg.criadoEm || msg.enviadoEm;
        return (
          <div key={msg.id ?? index} className={`history-message-row ${mesmoLado ? 'message-sent' : 'message-received'}`}>
            <AvatarUsuario user={propria ? usuario : {
              nome,
              fotoPerfil: autorId ? '/api/usuarios/' + autorId + '/foto' : null,
            }} />
            <div className={`history-message-card ${msg.visivelApenasSuporte ? 'mensagem-interna' : ''}`}>
              {msg.visivelApenasSuporte && <span className="nota-interna-identificacao"><LockKeyhole size={13} aria-hidden="true" /> Nota interna · equipe e administrador</span>}
              <header className="message-header">
                <strong>{propria ? 'Você' : nome} <span>· {perfil}</span></strong>
                <time dateTime={data || undefined}>{formatarDataHoraMensagem(data)}</time>
              </header>
              <p>{msg.texto ?? msg.conteudo}</p>
            </div>
          </div>
        );
      })}

      {erroEnvio && (
        <p className="mensagem-erro-conversa" role="alert">{erroEnvio}</p>
      )}

      {somenteLeitura ? <div className="history-message-composer-encerrado" role="status">
        <p>Consulta administrativa somente leitura. Mensagens e notas internas são exibidas para auditoria.</p>
      </div> : suporteSemParticipacao && !chamadoEncerrado ? (
        <div className="history-message-composer-encerrado" role="status">
          <p>Você pode ler a conversa. Para enviar mensagens, clique em Participar do atendimento.</p>
        </div>
      ) : !chamadoEncerrado ? (
        <form className="history-message-composer" onSubmit={handleEnviar}>
          {podeEnviarNotaInterna && <label className="nota-interna-controle">
            <input type="checkbox" checked={notaInterna} disabled={enviando}
              onChange={evento => setNotaInterna(evento.target.checked)} />
            <span>Nota interna — somente suporte</span>
          </label>}
          <textarea
            rows={1}
            aria-label={podeEnviarNotaInterna && notaInterna ? 'Nota interna para o suporte' : 'Mensagem para a conversa do chamado'}
            placeholder={podeEnviarNotaInterna && notaInterna ? 'Escreva uma nota interna. O cliente não verá esta mensagem.' : 'Digite uma mensagem... (Enter para enviar, Shift+Enter para quebrar linha)'}
            value={texto}
            onChange={e => {
              setTexto(e.target.value);
              if (erroEnvio) setErroEnvio('');
            }}
            onKeyDown={handleKeyDown}
            disabled={enviando}
          />
          <button
            type="submit"
            className="primary-button"
            disabled={enviando || !texto.trim()}
          >
            {enviando ? 'Enviando...' : podeEnviarNotaInterna && notaInterna ? 'Enviar nota interna' : 'Enviar mensagem'}
          </button>
        </form>
      ) : (
        <div className="history-message-composer-encerrado">
          <p>Este chamado está encerrado e não aceita novas mensagens.</p>
          {onReabrir && (chamado.statusRaw === 'RESOLVIDO' || chamado.status === 'Resolvido') && (
            <button
              type="button"
              className="secondary-button small-button btn-reabrir"
              onClick={onReabrir}
              disabled={reabrindo}
            >
              <RotateCcw size={12} /> {reabrindo ? 'Reabrindo chamado...' : 'Reabrir chamado'}
            </button>
          )}
        </div>
      )}
      <div ref={fimConversaRef} />
    </div>
  );
}

function DetalhesEmAtendimento({
  chamado,
  aoVoltar,
  ehSuporte,
  onNovaMensagem,
  onReabrir,
  reabrindo,
  onChamadoAtualizado,
}) {
  const { usuario } = useAutenticacao();
  const [assumindo, definirAssumindo] = useState(false);
  const jaParticipa = (chamado?.tecnicos || []).some(tecnico => String(tecnico.id) === String(usuario?.id))
    || (chamado?.responsavelId != null && String(chamado.responsavelId) === String(usuario?.id));
  const codigoAtual = (chamado?.statusRaw || codigosStatus[chamado?.status] || chamado?.status)?.replace('AGUARDANDO_CLIENTE', 'AGUARDANDO_SOLICITANTE');
  const statusExibido = nomesStatus[codigoAtual] || chamado?.status;
  const infoSla = calcularTempoRestanteSla(chamado?.prazoResolucao, chamado?.slaViolado || chamado?.slaExcedido, chamado?.slaTempoRestanteFormatado);

  const statusAtivo = ['ABERTO', 'EM_ANALISE', 'EM_ATENDIMENTO', 'AGUARDANDO_SOLICITANTE'].includes(codigoAtual);
  const podeEditar = ehSuporte && jaParticipa && statusAtivo;
  const podeAlterarStatus = podeEditar;
  const podeCancelar = (ehSuporte ? jaParticipa : usuario?.perfil === 'CLIENTE')
    && ['ABERTO', 'EM_ANALISE', 'AGUARDANDO_SOLICITANTE'].includes(codigoAtual);
  const podeAlterarPrioridade = ehSuporte && jaParticipa && codigoAtual === 'EM_ANALISE';

  const [statusSelecionado, setStatusSelecionado] = useState('');
  const [cancelamentoAberto, setCancelamentoAberto] = useState(false);
  const [motivoCancelamento, setMotivoCancelamento] = useState('');
  const [salvandoStatus, setSalvandoStatus] = useState(false);
  const [resolucaoAberta, setResolucaoAberta] = useState(false);

  const prioridadeRecebida = String(chamado?.prioridade || chamado?.priority || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toUpperCase();
  const prioridadeNormalizada = ['MELHORIA', 'BAIXA', 'MEDIA', 'ALTA', 'CRITICA'].includes(prioridadeRecebida) ? prioridadeRecebida : '';
  const [prioridadeSelecionada, setPrioridadeSelecionada] = useState(prioridadeNormalizada);
  const prioridadeAnterior = useRef(prioridadeNormalizada);
  useEffect(() => {
    const anterior = prioridadeAnterior.current;
    setPrioridadeSelecionada(atual => atual === anterior ? prioridadeNormalizada : atual);
    prioridadeAnterior.current = prioridadeNormalizada;
  }, [prioridadeNormalizada]);
  const [salvandoPrioridade, setSalvandoPrioridade] = useState(false);
  const categorias = { INDISPONIBILIDADE: 'Indisponibilidade', ERRO_FUNCIONAL: 'Erro funcional', DEFEITO_VISUAL: 'Defeito visual', LENTIDAO: 'Lentidão', ACESSO: 'Acesso', DUVIDA: 'Dúvida', MELHORIA: 'Melhoria', OUTRA: 'Outra' };
  const normalizarCategoria = valor => String(valor || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toUpperCase().replaceAll(' ', '_');
  const categoriaAtual = chamado?.categoriaPersonalizada ? 'OUTRA' : normalizarCategoria(chamado?.categoria);
  const [categoriaSelecionada, setCategoriaSelecionada] = useState(categorias[categoriaAtual] ? categoriaAtual : '');
  const [categoriaPersonalizada, setCategoriaPersonalizada] = useState(chamado?.categoriaPersonalizada || '');
  const categoriaAnterior = useRef(categoriaAtual);
  useEffect(() => {
    const normal = ['INDISPONIBILIDADE','ERRO_FUNCIONAL','DEFEITO_VISUAL','LENTIDAO','ACESSO','DUVIDA','MELHORIA','OUTRA'].includes(categoriaAtual) ? categoriaAtual : '';
    const anterior = categoriaAnterior.current;
    setCategoriaSelecionada(atual => atual === anterior || !atual ? normal : atual);
    categoriaAnterior.current = normal;
  }, [categoriaAtual]);
  const categoriaSemAlteracao = categoriaSelecionada === categoriaAtual && (categoriaSelecionada !== 'OUTRA' || categoriaPersonalizada.trim() === (chamado?.categoriaPersonalizada || ''));
  const categoriaInvalida = !categoriaSelecionada || (categoriaSelecionada === 'OUTRA' && categoriaPersonalizada.trim().length < 3);
  const classificacaoCompleta = Boolean(prioridadeNormalizada &&
    (categoriaAtual === 'OUTRA' ? chamado?.categoriaPersonalizada?.trim().length >= 3 : categorias[categoriaAtual]));
  const [salvandoCategoria, setSalvandoCategoria] = useState(false);

  const [feedbackAtendimento, setFeedbackAtendimento] = useState(null);

  if (!chamado) {
    return <div className="panel empty-state">Nenhum chamado para exibir.</div>;
  }

  if (['RESOLVIDO', 'FECHADO', 'CANCELADO'].includes(codigoAtual)) {
    return (
      <DetalhesEncerrados
        chamado={chamado}
        aoVoltar={aoVoltar}
        onNovaMensagem={onNovaMensagem}
        onReabrir={usuario?.perfil === 'CLIENTE' || (ehSuporte && jaParticipa) ? onReabrir : undefined}
        reabrindo={reabrindo}
        onChamadoAtualizado={onChamadoAtualizado}
      />
    );
  }

  const tituloExibicao = chamado.tituloGeradoIa?.trim() || chamado.classificacaoIa?.tituloGeradoIa?.trim() || chamado.titulo || chamado.title;
  const descricao = chamado.descricao || chamado.description || 'Sem descrição informada.';

  const handleConfirmarStatus = async (destino = statusSelecionado) => {
    if (usuario?.perfil === 'ADMIN') return;
    if (!destino || destino === codigoAtual || salvandoStatus) return;
    if (destino === 'RESOLVIDO') {
      if (podeAlterarStatus) setResolucaoAberta(true);
      return;
    }
    if (destino === 'CANCELADO' && motivoCancelamento.trim().length < 10) return;
    if (!classificacaoCompleta && !['EM_ANALISE', 'CANCELADO'].includes(destino)) {
      setFeedbackAtendimento({ tipo: 'erro', texto: 'Defina e salve a categoria e a prioridade antes de avançar o chamado.' });
      return;
    }
    setSalvandoStatus(true);
    setFeedbackAtendimento(null);
    try {
      const atualizado = await alterarStatus(chamado.id, destino, motivoCancelamento);
      setStatusSelecionado('');
      setFeedbackAtendimento({ tipo: 'sucesso', texto: 'Status alterado com sucesso!' });
      if (onChamadoAtualizado) onChamadoAtualizado(atualizado);
    } catch (err) {
      setFeedbackAtendimento({ tipo: 'erro', texto: err.message || 'Não foi possível alterar o status.' });
    } finally {
      setSalvandoStatus(false);
    }
  };

  const handleSalvarPrioridade = async () => {
    if (!prioridadeSelecionada || prioridadeSelecionada === prioridadeNormalizada || salvandoPrioridade) return;
    setSalvandoPrioridade(true);
    setFeedbackAtendimento(null);
    try {
      const atualizado = await alterarPrioridade(chamado.id, prioridadeSelecionada);
      setFeedbackAtendimento({ tipo: 'sucesso', texto: 'Prioridade alterada com sucesso!' });
      if (onChamadoAtualizado) onChamadoAtualizado(atualizado);
    } catch (err) {
      setFeedbackAtendimento({ tipo: 'erro', texto: err.message || 'Não foi possível alterar a prioridade.' });
    } finally {
      setSalvandoPrioridade(false);
    }
  };

  async function salvarCategoria() {
    if (categoriaInvalida || categoriaSemAlteracao || salvandoCategoria) return;
    setSalvandoCategoria(true); setFeedbackAtendimento(null);
    try {
      const atualizado = await alterarCategoria(chamado.id, categoriaSelecionada, categoriaPersonalizada);
      onChamadoAtualizado?.(atualizado);
      setFeedbackAtendimento({ tipo: 'sucesso', texto: 'Categoria atualizada com sucesso.' });
    } catch (erro) { setFeedbackAtendimento({ tipo: 'erro', texto: erro.message || 'Não foi possível alterar a categoria.' }); }
    finally { setSalvandoCategoria(false); }
  }

  async function assumirAtendimento() {
    if (assumindo || (jaParticipa && codigoAtual !== 'ABERTO')) return;
    definirAssumindo(true);
    setFeedbackAtendimento(null);
    try {
      const atualizado = await assumirChamado(chamado.id);
      onChamadoAtualizado?.(atualizado);
      setFeedbackAtendimento({ tipo: 'sucesso', texto: 'Você está na equipe deste chamado.' });
    } catch (erro) {
      setFeedbackAtendimento({ tipo: 'erro', texto: erro.message || 'Não foi possível participar do atendimento.' });
    } finally {
      definirAssumindo(false);
    }
  }

  return (
    <div className="history-page-shell">
      {resolucaoAberta && <ModalResolucao chamadoId={chamado.id} onFechar={() => setResolucaoAberta(false)}
        onSalvo={atualizado => { setResolucaoAberta(false); onChamadoAtualizado?.(atualizado); }} />}
      <button type="button" className="ticket-back-link" onClick={aoVoltar}>
        <ArrowLeft size={14} aria-hidden="true" /> Voltar à tela anterior
      </button>
      <div className="history-shell panel">
        <div className="history-layout">
          <section className="history-main-content" aria-label="Informações do chamado">
            <div className="history-header-row">
              <span className="history-ticket-code">{chamado.protocolo || `#${chamado.id}`}</span>
              <div className="header-tags">
                <ChamadoBadge tipo="prioridade" valor={chamado.prioridade || chamado.priority} />
                <ChamadoBadge valor={statusExibido} />
              </div>
            </div>

            <h1 className="history-title">{tituloExibicao}</h1>
            <p className="history-description">{descricao}</p>

            <PainelIa chamado={chamado} />

            <div className="history-people-row">
              <div className="history-person-box">
                <span className="history-person-label">Solicitante</span>
                <strong>{chamado.solicitanteNome || 'Cliente'}</strong>
                {chamado.solicitanteEmail && <small>{chamado.solicitanteEmail}</small>}
              </div>
              <div className="history-person-box">
                <span className="history-person-label">Técnicos do chamado</span>
                <strong>{chamado.responsavelNome || 'Não atribuído'}</strong>
              </div>
            </div>

            <SecaoConversa
              chamado={chamado}
              onNovaMensagem={onNovaMensagem}
              onReabrir={onReabrir}
              reabrindo={reabrindo}
            />
            <SecaoAnexos anexos={(chamado.anexos || []).filter(a => !a.resolucaoId)} />
            <SecaoResolucoes chamadoId={chamado.id} revisao={chamado.resolvidoEm}
              renderAnexos={anexos => <SecaoAnexos anexos={anexos} />} />
          </section>

          <aside className="history-sidebar">
            <div className="history-summary-card">
              <div className="summary-header">
                <span className="summary-label">COBYTE</span>
                <ChamadoBadge valor={statusExibido} />
              </div>

              <div className="summary-grid">
                <div className="summary-item">
                  <span>SLA definido pela empresa</span>
                  <strong>{chamado.sla || 'Sem SLA'}</strong>
                </div>
                <div className={`summary-item ${infoSla.excedido ? 'sla-atrasado' : ''}`}>
                  <span>Tempo Restante</span>
                  <strong className={infoSla.excedido ? 'texto-alerta-sla' : ''}>
                    {infoSla.excedido && <AlertTriangle size={13} style={{ display: 'inline', marginRight: 4, verticalAlign: 'text-bottom' }} />}
                    {infoSla.texto}
                  </strong>
                </div>
                <div className="summary-item">
                  <span>Prioridade</span>
                  <strong>{chamado.prioridade || chamado.priority}</strong>
                </div>
                <div className="summary-item">
                  <span>Técnicos do chamado</span>
                  <strong>{chamado.responsavelNome || 'Não atribuído'}</strong>
                </div>
                <div className="summary-item">
                  <span>Categoria</span>
                  <strong>{chamado.categoria || chamado.category}</strong>
                </div>
                <div className="summary-item">
                  <span>Origem</span>
                  <strong>{chamado.origem || 'PORTAL_TEXTO'}</strong>
                </div>
                <div className="summary-item">
                  <span>Data de Abertura</span>
                  <strong>{formatarData(chamado.dataCriacao || chamado.abertoEm)}</strong>
                </div>
                <div className="summary-item">
                  <span>Prazo Limite</span>
                  <strong>{formatarData(chamado.prazoResolucao)}</strong>
                </div>
              </div>
            </div>

            <div className="history-info-card">
              <h4>Atendimento</h4>
              {ehSuporte && statusAtivo && <div className="assumir-chamado">
                <button type="button" className="primary-button" onClick={assumirAtendimento}
                  disabled={assumindo || salvandoStatus || salvandoPrioridade || (jaParticipa && codigoAtual !== 'ABERTO')}>
                  {assumindo ? (jaParticipa ? 'Iniciando análise...' : 'Entrando...') : jaParticipa ? (codigoAtual === 'ABERTO' ? 'Iniciar análise' : 'Você já está neste chamado') : 'Participar do atendimento'}
                </button>
                <p>{jaParticipa ? (codigoAtual === 'ABERTO' ? 'Você já está atribuído a este chamado. Inicie a análise para começar o atendimento.' : 'Você já participa deste atendimento.') : 'Mais de um técnico pode participar deste atendimento.'}</p>
              </div>}
              {ehSuporte || podeCancelar ? (
                <>
                  <div className="atendimento-status-atual">
                    <span>Status atual:</span>
                    <ChamadoBadge valor={statusExibido} />
                  </div>

                  {feedbackAtendimento && (
                    <p className={`aviso-atendimento ${feedbackAtendimento.tipo}`} role="alert">
                      {feedbackAtendimento.texto}
                    </p>
                  )}

                  <div className="history-form-stack">
                    {podeAlterarStatus && (
                      <div className="status-fixed-group">
                        {!classificacaoCompleta && <p className="classificacao-obrigatoria" role="status">Categoria e prioridade são obrigatórias. Salve os dois campos em Em análise antes de avançar.</p>}
                        <SelectStatus
                          statusAtual={codigoAtual}
                          valor={statusSelecionado}
                          aoAlterar={setStatusSelecionado}
                          ocultarCancelamento
                          classificacaoCompleta={classificacaoCompleta}
                          desabilitado={salvandoStatus}
                        />
                        <button
                          type="button"
                          className="primary-button small-button btn-confirmar-status"
                          onClick={() => handleConfirmarStatus()}
                          disabled={salvandoStatus || salvandoPrioridade || salvandoCategoria || !statusSelecionado || statusSelecionado === codigoAtual || (!classificacaoCompleta && !['EM_ANALISE', 'CANCELADO'].includes(statusSelecionado))}
                        >
                          {salvandoStatus ? 'Salvando...' : statusSelecionado === 'RESOLVIDO' ? 'Comprovar resolução' : 'Confirmar Status'}
                        </button>
                      </div>
                    )}

                    {podeAlterarPrioridade && <div className="status-fixed-group prioridade-group">
                      <label className="select-status"><span className="select-status-label">Alterar categoria</span>
                        <select className="select-status-input" value={categoriaSelecionada} disabled={salvandoCategoria || salvandoStatus || salvandoPrioridade}
                          onChange={e => setCategoriaSelecionada(e.target.value)}>
                          <option value="" disabled>Selecione a categoria</option>
                          {Object.entries(categorias).map(([valor, nome]) => <option key={valor} value={valor}>{nome}</option>)}
                        </select>
                      </label>
                      {categoriaSelecionada === 'OUTRA' && <label className="select-status">
                        <span className="select-status-label">Qual categoria?</span>
                        <input className="select-status-input" type="text" required minLength={3} maxLength={100}
                          value={categoriaPersonalizada} onChange={e => setCategoriaPersonalizada(e.target.value)}
                          disabled={salvandoCategoria || salvandoStatus || salvandoPrioridade}
                          placeholder="Informe a categoria" />
                        <small>De 3 a 100 caracteres.</small>
                      </label>}
                      <button type="button" className="secondary-button small-button btn-salvar-prioridade"
                        disabled={salvandoCategoria || salvandoStatus || salvandoPrioridade || categoriaInvalida || categoriaSemAlteracao}
                        onClick={salvarCategoria}>{salvandoCategoria ? 'Salvando...' : 'Salvar categoria'}</button>
                    </div>}
                    {podeAlterarPrioridade && (
                      <div className="status-fixed-group prioridade-group">
                        <label className="select-status">
                          <span className="select-status-label">Alterar prioridade</span>
                          <span className="select-status-control">
                            <select
                              className="select-status-input"
                              value={prioridadeSelecionada}
                              onChange={(e) => setPrioridadeSelecionada(e.target.value)}
                              disabled={salvandoPrioridade || salvandoCategoria || salvandoStatus}
                            >
                              <option value="" disabled>Selecione a prioridade</option>
                              <option value="MELHORIA">Melhoria</option>
                              <option value="BAIXA">Baixa</option>
                              <option value="MEDIA">Média</option>
                              <option value="ALTA">Alta</option>
                              <option value="CRITICA">Crítica</option>
                            </select>
                            <svg className="select-status-arrow" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true"><path d="m6 9 6 6 6-6"/></svg>
                          </span>
                        </label>
                        <button
                          type="button"
                          className="secondary-button small-button btn-salvar-prioridade"
                          onClick={handleSalvarPrioridade}
                          disabled={salvandoPrioridade || !prioridadeSelecionada || prioridadeSelecionada === prioridadeNormalizada}
                        >
                          {salvandoPrioridade ? 'Salvando...' : 'Salvar Prioridade'}
                        </button>
                      </div>
                    )}
                  </div>
                  {podeCancelar && <section className="cancelamento-separado">
                    <button type="button" className="btn-abrir-cancelamento" aria-expanded={cancelamentoAberto}
                      disabled={salvandoStatus} onClick={() => setCancelamentoAberto(!cancelamentoAberto)}>
                      {cancelamentoAberto ? 'Voltar sem cancelar' : 'Cancelar chamado'}
                    </button>
                    {cancelamentoAberto && <div className="cancelamento-formulario">
                      <label className="cancellation-reason">Motivo do cancelamento
                        <textarea required minLength={10} maxLength={4000} rows={4} value={motivoCancelamento}
                          onChange={e => setMotivoCancelamento(e.target.value)} disabled={salvandoStatus}
                          placeholder="Explique por que o chamado deve ser cancelado." />
                        <small>De 10 a 4000 caracteres. Seu nome e a data ficarão registrados.</small>
                      </label>
                      <button type="button" className="btn-confirmar-cancelamento"
                        disabled={salvandoStatus || motivoCancelamento.trim().length < 10}
                        onClick={() => handleConfirmarStatus('CANCELADO')}>
                        {salvandoStatus ? 'Cancelando...' : 'Confirmar cancelamento'}
                      </button>
                    </div>}
                  </section>}
                </>
              ) : (
                <div className="atendimento-status-atual">
                  <span>Status atual</span>
                  <ChamadoBadge valor={statusExibido} />
                </div>
              )}
            </div>
          </aside>
        </div>
      </div>
    </div>
  );
}

function DetalhesEncerrados({ chamado, aoVoltar, onNovaMensagem, onReabrir, reabrindo, onChamadoAtualizado }) {
  const { usuario } = useAutenticacao();
  const [fechando, setFechando] = useState(false);
  const [confirmacaoFechamento, setConfirmacaoFechamento] = useState(false);
  const [erroFechamento, setErroFechamento] = useState('');
  const resolvido = chamado?.statusRaw === 'RESOLVIDO' || chamado?.status === 'Resolvido';
  async function confirmarResolucao() {
    if (fechando || !confirmacaoFechamento || !resolvido || usuario?.perfil !== 'CLIENTE') return;
    setFechando(true);
    setErroFechamento('');
    try {
      const atualizado = await alterarStatus(chamado.id, 'FECHADO');
      setConfirmacaoFechamento(false);
      onChamadoAtualizado?.(atualizado);
    } catch (erro) {
      setErroFechamento(erro.message);
    } finally {
      setFechando(false);
    }
  }
  if (!chamado) {
    return <div className="panel empty-state">Nenhum chamado resolvido para exibir.</div>;
  }

  const tituloExibicao = chamado.tituloGeradoIa?.trim() || chamado.classificacaoIa?.tituloGeradoIa?.trim() || chamado.titulo || chamado.title;
  const descricao = chamado.descricao || chamado.description || 'Chamado encerrado com sucesso.';
  const dataResolucao = formatarData(chamado.canceladoEm || chamado.resolvidoEm || chamado.resolvedAt || chamado.dataCriacao || chamado.abertoEm);
  const statusExibido = nomesStatus[codigosStatus[chamado.status] || chamado.status] || chamado.status;

  return (
    <div className="history-page-shell">
      <ConfirmDialog
        open={confirmacaoFechamento && resolvido && usuario?.perfil === 'CLIENTE'}
        title="Confirmar resolução e fechar o chamado?"
        message={erroFechamento || "Confirme que o problema foi resolvido. Ao fechar, este chamado não poderá mais ser reaberto."}
        confirmLabel={fechando ? 'Fechando...' : 'Sim, fechar chamado'}
        Icone={CircleCheck}
        busy={fechando}
        onConfirm={confirmarResolucao}
        onCancel={() => { if (!fechando) setConfirmacaoFechamento(false); }}
      />
      <button type="button" className="ticket-back-link" onClick={aoVoltar}>
        <ArrowLeft size={14} aria-hidden="true" /> Voltar à tela anterior
      </button>
      <div className="history-shell panel">
        <div className="history-layout">
          <section className="history-main-content" aria-label="Informações do chamado">
            <div className="history-header-row">
              <span className="history-ticket-code">{chamado.protocolo || `#${chamado.id}`}</span>
              <div className="header-tags">
                <ChamadoBadge tipo="prioridade" valor={chamado.prioridade || chamado.priority} />
                <ChamadoBadge valor={statusExibido} />
              </div>
            </div>

            <h1 className="history-title">{tituloExibicao}</h1>
            <p className="history-description">{descricao}</p>

            <PainelIa chamado={chamado} />

            <div className="history-people-row">
              <div className="history-person-box">
                <span className="history-person-label">Solicitante</span>
                <strong>{chamado.solicitanteNome || 'Cliente'}</strong>
                {chamado.solicitanteEmail && <small>{chamado.solicitanteEmail}</small>}
              </div>
              <div className="history-person-box">
                <span className="history-person-label">Técnicos do chamado</span>
                <strong>{chamado.responsavelNome || 'Não atribuído'}</strong>
              </div>
            </div>

            <SecaoConversa
              chamado={chamado}
              onNovaMensagem={onNovaMensagem}
              onReabrir={onReabrir}
              reabrindo={reabrindo}
            />
            <SecaoAnexos anexos={(chamado.anexos || []).filter(a => !a.resolucaoId)} />
            <SecaoResolucoes chamadoId={chamado.id} revisao={chamado.resolvidoEm}
              renderAnexos={anexos => <SecaoAnexos anexos={anexos} />} />


          </section>

          <aside className="history-sidebar">
            <AvaliacaoAtendimento chamado={chamado} onAtualizado={onChamadoAtualizado} />
            <div className="history-summary-card">
              <div className="summary-header">
                <span className="summary-label">COBYTE</span>
                <ChamadoBadge valor={statusExibido} />
              </div>

              <div className="summary-grid">
                <div className="summary-item"><span>Prioridade</span><strong>{chamado.prioridade || chamado.priority}</strong></div>
                <div className="summary-item"><span>Técnicos do chamado</span><strong>{chamado.responsavelNome || 'Não atribuído'}</strong></div>
                <div className="summary-item"><span>Categoria</span><strong>{chamado.categoria || chamado.category}</strong></div>
                <div className="summary-item"><span>Origem</span><strong>{chamado.origem || 'PORTAL_TEXTO'}</strong></div>
                <div className="summary-item"><span>Concluído em</span><strong>{dataResolucao}</strong></div>
                <div className="summary-item"><span>Data de abertura</span><strong>{formatarData(chamado.dataCriacao || chamado.abertoEm)}</strong></div>
              </div>

              <button type="button" className="secondary-button wide-button" onClick={aoVoltar}>
                Voltar à tela anterior
              </button>
            </div>

            <div className="history-info-card">
              <h4>Atendimento</h4>
              <p style={{ marginBottom: '16px' }}>{resolvido ? 'Solução aplicada. Um cliente da empresa pode confirmar o encerramento ou reabrir o atendimento.' : (statusExibido === 'Cancelado' ? 'Este chamado foi cancelado. Confira o motivo abaixo.' : 'Atendimento concluído. Obrigado por contar com nossa equipe!')}</p>
              {chamado.motivoCancelamento && <section className="cancellation-report">
                <h4>Relatório de cancelamento</h4>
                <p>{chamado.motivoCancelamento}</p>
                <small>{chamado.canceladoPorNome} · {formatarDataHoraMensagem(chamado.canceladoEm)}</small>
              </section>}
              {erroFechamento && <p role="alert">{erroFechamento}</p>}
              {resolvido && usuario?.perfil === 'CLIENTE' && <button type="button"
                className="primary-button wide-button" disabled={fechando} onClick={() => { setErroFechamento(''); setConfirmacaoFechamento(true); }}>
                {fechando ? 'Fechando...' : 'Confirmar resolução e fechar'}
              </button>}
              {onReabrir && resolvido && (
                <button
                  type="button"
                  className="primary-button wide-button"
                  onClick={onReabrir}
                  disabled={reabrindo}
                  style={{ marginTop: '10px' }}
                >
                  <RotateCcw size={14} /> {reabrindo ? 'Reabrindo chamado...' : 'Reabrir chamado'}
                </button>
              )}
            </div>
          </aside>
        </div>
      </div>
    </div>
  );
}

export default function DetalhesChamado() {
  const { id, ticketId } = useParams();
  const { pathname: caminho } = useLocation();
  const navegar = useNavigate();
  const { usuario } = useAutenticacao();

  const codigo = id || ticketId;

  const [chamado, setChamado] = useState(null);
  const [loading, setLoading] = useState(Boolean(codigo));
  const [error, setError] = useState(codigo ? null : 'Código do chamado não fornecido.');
  const [reabrindo, setReabrindo] = useState(false);
  const [tentativa, setTentativa] = useState(0);
  const atualizacoes = useRef(null);
  const atualizadorConversa = useRef(null);
  const chave = [codigo, usuario?.id, usuario?.perfil, usuario?.empresaId].join(':');

  useEffect(() => {
    if (!codigo) return;
    const controle = criarControleDetalheChamado(chave);
    atualizacoes.current = controle;
    const leitura = controle.iniciarLeitura();

    async function carregar() {
      try {
        setLoading(true);
        setChamado(null);
        setError(null);
        const dados = await obterChamadoPorId(codigo, { signal: leitura.signal });
        if (leitura.vigente()) {
          setChamado(dados);
        }
      } catch (err) {
        if (leitura.vigente()) {
          setError(err.message || 'Não foi possível carregar os dados do chamado.');
        }
      } finally {
        if (leitura.vigente()) {
          setLoading(false);
        }
      }
    }

    carregar();

    return () => {
      controle.encerrar();
    };
  }, [codigo, tentativa, chave]);

  useEffect(() => {
    if (!chamado?.id) return;
    const controle = atualizacoes.current;
    if (!controle?.ativo || controle.chave !== chave) return;
    let triagemAnterior = chamado.triagemStatus;
    const acompanhamento = acompanharConversa({
      controle,
      consultar: signal => obterAtualizacaoConversa(codigo, { signal }),
      visivel: () => !document.hidden,
      aoReceber: dados => {
        if (['PENDENTE', 'PROCESSANDO'].includes(triagemAnterior)
            && !['PENDENTE', 'PROCESSANDO'].includes(dados.triagemStatus)) {
          window.dispatchEvent(new Event(EVENTO_NOTIFICACOES));
        }
        triagemAnterior = dados.triagemStatus;
        setError(null);
        setChamado(anterior => mesclarAtualizacaoConversa(anterior, dados));
      },
      aoFalhar: () => setError('Não foi possível atualizar a conversa. Tentaremos novamente automaticamente.'),
    });
    atualizadorConversa.current = acompanhamento;
    const voltarAba = () => { if (!document.hidden) void acompanhamento.atualizar(); };
    document.addEventListener('visibilitychange', voltarAba);
    window.addEventListener('focus', voltarAba);
    window.addEventListener('online', voltarAba);
    return () => {
      acompanhamento.encerrar();
      if (atualizadorConversa.current === acompanhamento) atualizadorConversa.current = null;
      document.removeEventListener('visibilitychange', voltarAba);
      window.removeEventListener('focus', voltarAba);
      window.removeEventListener('online', voltarAba);
    };
  }, [codigo, chave, chamado?.id, chamado?.triagemStatus, tentativa]);

  const origem = caminho.split('/')[1];
  const destino = usuario?.perfil === 'ADMIN' ? '/admin/chamados'
    : ['dashboard', 'chamados', 'chamados-empresa', 'meus-chamados', 'historico'].includes(origem) ? '/' + origem : '/chamados';
  const voltar = () => {
    // Retorna à tela realmente visitada antes do detalhe, inclusive dashboard e notificações.
    // Links diretos e novas abas não possuem uma página anterior dentro da aplicação.
    if (typeof window.history.state?.idx === 'number' && window.history.state.idx > 0) {
      navegar(-1);
    } else {
      navegar(destino, { replace: true });
    }
  };

  const handleNovaMensagem = (novaMsg) => {
    const controle = atualizacoes.current;
    if (!controle?.ativo || controle.chave !== chave) return;
    controle.invalidar();
    setChamado(prev => {
      if (!prev) return prev;
      const historicoAtual = Array.isArray(prev.historico) ? prev.historico
        : Array.isArray(prev.historicoMensagens) ? prev.historicoMensagens : [];
      const novoHistorico = [...historicoAtual, novaMsg];
      return {
        ...prev,
        historico: novoHistorico,
        historicoMensagens: novoHistorico,
      };
    });
    // Reconsulta conversa, status e SLA sem desmontar o formulário ou baixar anexos.
    void atualizadorConversa.current?.atualizar();
  };

  const aplicarAlteracao = (atualizado) => {
    const controle = atualizacoes.current;
    if (!controle?.ativo || controle.chave !== chave || String(atualizado.id) !== String(codigo)) return;
    controle.invalidar();
    setChamado(anterior => ({
      ...anterior, ...atualizado,
      anexos: anterior?.anexos || [],
      historico: anterior?.historico || [],
      historicoMensagens: anterior?.historicoMensagens || [],
    }));
  };

  const handleReabrir = async () => {
    if (usuario?.perfil === 'ADMIN') return;
    if (!codigo || reabrindo) return;
    setReabrindo(true);
    try {
      const atualizado = await reabrirChamado(codigo);
      aplicarAlteracao(atualizado);
    } catch (err) {
      setError(err.message || 'Não foi possível reabrir o chamado.');
    } finally {
      setReabrindo(false);
    }
  };

  // RBAC no front-end
  const ehSuporte =
    usuario?.perfil === 'SUPORTE' || (!usuario?.perfil && usuario?.role === 'support');

  // A API valida a empresa e o perfil antes de retornar o chamado.
  const chamadoVisivel = chamado;

  return (
    <div className="detalhes-chamado-page">
      {usuario?.perfil === 'ADMIN' && <div className="auditoria-somente-leitura" role="status">
        Modo de auditoria · Você pode consultar o atendimento completo, incluindo notas internas e evidências. Alterações operacionais estão bloqueadas.
      </div>}
      {error && <EstadoConteudo tipo="erro" mensagem={error} onTentar={() => setTentativa(v => v + 1)} />}
      {!loading && chamado?.avisosCarregamento?.length > 0 && <EstadoConteudo tipo="erro"
        mensagem={chamado.avisosCarregamento.join(' ')} onTentar={() => setTentativa(v => v + 1)} />}
      {loading ? (
        <EstadoConteudo tipo="carregando" variante="detalhes" mensagem="Carregando chamado..." />
      ) : chamadoVisivel ? (
        <DetalhesEmAtendimento
          key={chamadoVisivel.id}
          chamado={chamadoVisivel}
          aoVoltar={voltar}
          ehSuporte={ehSuporte}
          onNovaMensagem={handleNovaMensagem}
          onReabrir={usuario?.perfil === 'ADMIN' ? undefined : handleReabrir}
          reabrindo={reabrindo}
          onChamadoAtualizado={aplicarAlteracao}
        />
      ) : (
        <>
          <button type="button" className="ticket-back-link" onClick={voltar}>
            <ArrowLeft size={14} aria-hidden="true" /> Voltar à tela anterior
          </button>
          <p className="panel empty-state" role="status">
            Chamado não encontrado ou indisponível para este usuário.
          </p>
        </>
      )}
    </div>
  );
}
