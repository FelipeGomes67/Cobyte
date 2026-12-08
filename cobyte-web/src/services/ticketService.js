import { carregarAtualizacaoConversa } from '../utils/atualizacaoConversa.js';
import api, { obterToken } from './api.js';
import { prepararArquivoAudio } from './sttService.js';
import { validarResolucao, validarPaginaResolucoes } from '../utils/evidenciasResolucao';

export function gerarTituloDeDescricao(descricao) {
  if (!descricao) return 'Abertura de Chamado';
  const primeiraLinha = descricao.trim().split('\n')[0].trim();
  const primeiraFrase = primeiraLinha.split(/[.?!]/)[0].trim();
  const base = primeiraFrase || primeiraLinha || 'Abertura de Chamado';
  return base.length > 120 ? `${base.slice(0, 117)}...` : base;
}

/**
 * Criação real de chamado na cobyte-api com multipart, anexo obrigatório e triagem por IA
 */
export async function criarChamadoApi({
  titulo,
  descricao,
  origem = 'TEXTO',
  duracaoAudioSegundos = null,
  arquivos = [],
  audio = null,
}) {
  const descricaoFinal = (descricao || '').trim();
  if (!descricaoFinal) {
    throw new Error('A descrição do problema é obrigatória.');
  }

  if (!arquivos || arquivos.length === 0) {
    throw new Error('É obrigatório anexar um arquivo para abrir o chamado.');
  }

  const tituloFinal = (titulo || gerarTituloDeDescricao(descricaoFinal)).trim();
  const formData = new FormData();

  const origemUpper = String(origem || '').toUpperCase();
  const ehVoz = origemUpper === 'VOZ' || origemUpper === 'AUDIO_VOZ';
  const origemEnum = ehVoz ? 'VOZ' : 'TEXTO';

  // DTO JSON para @RequestPart("chamado")
  const chamadoPayload = {
    titulo: tituloFinal,
    descricao: descricaoFinal,
    origem: origemEnum,
    duracaoAudioSegundos: duracaoAudioSegundos ? Number(duracaoAudioSegundos) : null,
  };

  formData.append(
    'chamado',
    new Blob([JSON.stringify(chamadoPayload)], { type: 'application/json' })
  );

  // Campos diretos para compatibilidade com handlers multipart
  formData.append('descricao', descricaoFinal);
  formData.append('titulo', tituloFinal);

  // Arquivos anexos obrigatórios
  arquivos.forEach((file) => {
    formData.append('arquivos', file);
    formData.append('arquivo', file);
  });

  // Áudio original se houver
  if (audio) {
    const audioFinal = await prepararArquivoAudio(audio);
    formData.append('audio', audioFinal, audioFinal.name || 'gravacao.wav');
  }

  const { data } = await api.post('/chamados', formData, {
    timeout: 90000,
    headers: {
      'Content-Type': 'multipart/form-data',
    },
  });

  return data;
}

export function formatarNomeStatus(status) {
  if (!status) return 'Aberto';
  const normalizado = String(status).toUpperCase();
  switch (normalizado) {
    case 'ABERTO':
      return 'Aberto';
    case 'EM_ANALISE':
      return 'Em análise';
    case 'EM_ATENDIMENTO':
    case 'EM_ANDAMENTO':
      return 'Em atendimento';
    case 'AGUARDANDO_CLIENTE':
    case 'AGUARDANDO_SOLICITANTE':
      return 'Aguardando solicitante';
    case 'RESOLVIDO':
      return 'Resolvido';
    case 'FECHADO':
      return 'Fechado';
    case 'CANCELADO':
      return 'Cancelado';
    default:
      return status;
  }
}

export function formatarNomePrioridade(prioridade) {
  if (!prioridade) return 'A definir';
  const normalizada = String(prioridade).toUpperCase();
  switch (normalizada) {
    case 'CRITICA':
      return 'Crítica';
    case 'ALTA':
      return 'Alta';
    case 'MEDIA':
      return 'Média';
    case 'BAIXA':
      return 'Baixa';
    case 'MELHORIA':
      return 'Melhoria';
    default:
      return prioridade;
  }
}

export function formatarNomeCategoria(categoria) {
  if (!categoria) return 'A definir';
  const normalizada = String(categoria).toUpperCase();
  switch (normalizada) {
    case 'INDISPONIBILIDADE':
      return 'Indisponibilidade';
    case 'ERRO_FUNCIONAL':
      return 'Erro Funcional';
    case 'DEFEITO_VISUAL':
      return 'Defeito visual';
    case 'LENTIDAO':
      return 'Lentidão';
    case 'ACESSO':
      return 'Acesso';
    case 'DUVIDA':
      return 'Dúvida';
    case 'MELHORIA':
      return 'Melhoria';
    default:
      return categoria;
  }
}

function primeiroTexto(...valores) {
  return valores.find(valor => typeof valor === 'string' && valor.trim())?.trim() || null;
}

export function mapearChamadoApi(c) {
  const tituloOriginal = primeiroTexto(c.titulo, c.title) || 'Chamado sem título';
  const tituloIa = primeiroTexto(c.tituloGeradoIa, c.classificacaoIa?.tituloGeradoIa);
  const statusFormatado = formatarNomeStatus(c.status);
  const cancelado = statusFormatado === 'Cancelado';
  const foraDoEscopo = c.foraDoEscopo === true || (c.status === 'CANCELADO' && c.motivoCancelamento?.startsWith('Cancelado pela IA:'));
  const prioridadeFormatada = cancelado ? 'Cancelado' : formatarNomePrioridade(c.prioridade || c.priority);
  const categoriaFormatada = cancelado ? 'Cancelado' : c.categoriaPersonalizada?.trim() || formatarNomeCategoria(c.categoria || c.category);
  const dataCriacao = c.abertoEm || c.createdAt || new Date().toISOString();

  return {
    id: c.id,
    chamadoId: c.id,
    triagemStatus: c.triagemStatus || null,
    notaAvaliacao: c.notaAvaliacao ?? null,
    comentarioAvaliacao: c.comentarioAvaliacao ?? null,
    avaliadoEm: c.avaliadoEm ?? null,
    motivoCancelamento: c.motivoCancelamento || null,
    canceladoEm: c.canceladoEm || null,
    historicoStatus: Array.isArray(c.historicoStatus) ? c.historicoStatus : [],
    canceladoPorNome: c.canceladoPorNome || null,
    canceladoPorId: c.canceladoPorId || null,
    protocolo: c.protocolo || `#${c.id}`,
    foraDoEscopo,
    tituloOriginal,
    tituloGeradoIa: tituloIa,
    titulo: tituloIa || tituloOriginal,
    title: tituloIa || tituloOriginal,
    descricao: c.descricao || c.description || '',
    description: c.descricao || c.description || '',
    status: statusFormatado,
    statusRaw: c.status,
    prioridade: prioridadeFormatada,
    priority: prioridadeFormatada,
    categoriaPersonalizada: c.categoriaPersonalizada || null,
    categoria: categoriaFormatada,
    category: categoriaFormatada,
    dataCriacao,
    createdAt: dataCriacao,
    abertoEm: dataCriacao,
    resolvedAt: c.resolvidoEm || c.resolvedAt || null,
    resolvidoEm: c.resolvidoEm || c.resolvedAt || null,
    solicitanteId: c.solicitanteId ?? (c.solicitante && typeof c.solicitante === 'object' ? c.solicitante.id : null),
    ownerId: c.solicitanteId ?? (c.solicitante && typeof c.solicitante === 'object' ? c.solicitante.id : c.solicitante) ?? c.ownerId,
    solicitante: c.solicitante,
    responsavelId: c.responsavelId ?? c.responsavel?.id ?? null,
    tecnicos: Array.isArray(c.tecnicos) ? c.tecnicos : [],
    origem: c.origemFrontend || c.origem || null,
    slaTempoRestanteFormatado: c.slaTempoRestanteFormatado || null,
    temNovaMensagem: Boolean(c.temNovaMensagem) && !['Resolvido', 'Fechado', 'Cancelado'].includes(statusFormatado),
    responsavel: c.responsavel,
    empresa: c.empresa,
    rating: c.notaAvaliacao ?? null,
    firstResponseMinutes: c.primeiraRespostaEm && c.abertoEm ? (new Date(c.primeiraRespostaEm) - new Date(c.abertoEm)) / 60000 : null,
    slaDueAt: c.prazoResolucao || null,
    slaStatus: c.slaResolucao || c.slaStatus,
    slaPausado: Boolean(c.slaPausado),
    slaResolucaoRestanteSegundos: c.slaResolucaoRestanteSegundos ?? null,
    slaConsultadoEm: Date.now(),
    assigneeName: typeof c.responsavel === 'string' ? c.responsavel : c.responsavel?.nome,
    requesterName: c.solicitante,
    companyName: c.empresa,
  };
}

export async function obterMeusChamados() {
  try {
    const lista = [];
    let page = 0;
    let totalPages = 1;
    do {
      const { data } = await api.get('/chamados', { params: { page, size: 100 } });
      if (Array.isArray(data)) return data.map(mapearChamadoApi);
      lista.push(...(data.content || []));
      totalPages = data.totalPages || 0;
      page++;
    } while (page < totalPages);
    return [...new Map(lista.map(c => [c.id, c])).values()].map(mapearChamadoApi);
  } catch (error) {
    throw new Error(error?.message || 'Falha ao carregar chamados. Verifique sua conexão e tente novamente.', { cause: error });
  }
}

export async function obterChamadosDaEmpresa(empresaId) {
  if (empresaId == null || empresaId === '') throw new Error('Vincule uma empresa ao seu perfil para consultar os chamados.');
  try {
    const { data } = await api.get(`/chamados/empresa/${encodeURIComponent(empresaId)}`);
    return data.map(mapearChamadoApi);
  } catch (erro) {
    throw new Error(erro?.response?.data?.message || erro?.message || 'Não foi possível carregar os chamados da empresa.', { cause: erro });
  }
}

/** Converte string | { nome, name, ... } em texto exibível (evita renderizar objetos no JSX). */
function textoDe(valor) {
  if (valor === null || valor === undefined) return '';
  if (typeof valor === 'string' || typeof valor === 'number') return String(valor);
  return String(valor.nome ?? valor.name ?? valor.razaoSocial ?? valor.nomeFantasia ?? '');
}

export function formatarSla(minutos) {
  if (minutos === null || minutos === undefined || Number.isNaN(Number(minutos))) return 'Sem SLA';
  const total = Number(minutos);
  if (total % 60 === 0) return `${total / 60}h`;
  return total > 60 ? `${Math.floor(total / 60)}h${String(total % 60).padStart(2, '0')}` : `${total} min`;
}

export function mapearAnexoApi(a, indice) {
  const id = a.id ?? indice;
  const nomeArquivo = a.nomeArquivo || a.nomeOriginal || a.nome || a.filename || a.name || `Anexo ${indice + 1}`;
  const tipoMime = a.tipoConteudo || a.contentType || a.tipo || a.mimeType || 'application/octet-stream';
  const urlDownload = a.downloadUrl || (a.id ? `/api/chamados/anexos/${a.id}/download` : (a.url || ''));

  return {
    id,
    nomeArquivo,
    nome: nomeArquivo,
    tipoMime,
    tipo: tipoMime,
    tamanhoBytes: a.tamanhoBytes ?? a.tamanho ?? a.size ?? null,
    urlDownload,
    url: urlDownload,
    enviadoEm: a.enviadoEm || a.createdAt || null,
    resolucaoId: a.resolucaoId ?? null,
  };
}

export function mapearMensagemApi(m, indice) {
  const perfil = String(m.autorPerfil ?? m.perfilUsuario ?? m.perfil ?? m.tipo ?? '').toUpperCase();
  return {
    id: m.id ?? indice,
    autorId: m.autorId ?? m.usuarioId ?? null,
    autorPerfil: perfil,
    autor: textoDe(m.autorNome ?? m.autor ?? m.usuario ?? m.remetente) || 'Usuário',
    texto: m.texto || m.mensagem || m.conteudo || '',
    criadoEm: m.criadoEm || m.enviadoEm || m.createdAt || m.data || null,
    ehSuporte: m.ehSuporte ?? ['SUPORTE', 'ADMIN'].includes(perfil),
    visivelApenasSuporte: m.visivelApenasSuporte === true,
  };
}

/** Detalhe completo: mapeia rigorosamente os campos do ChamadoResponse e relacionamentos. */
export function mapearDetalheChamadoApi(c) {
  const base = mapearChamadoApi(c);
  const classificacao = c.classificacaoIa || c.classificacao || {};
  const slaMetaMinutos = c.slaMetaMinutos
    ?? c.sla?.metaMinutos
    ?? classificacao.slaMetaMinutos
    ?? (typeof c.sla === 'number' ? c.sla : null);

  const clienteBruto = c.cliente ?? c.solicitante;
  const clienteNome = typeof clienteBruto === 'string'
    ? clienteBruto
    : (clienteBruto?.nome || 'Cliente');
  const clienteEmail = c.solicitanteEmail
    || (typeof clienteBruto === 'object' ? clienteBruto?.email : '')
    || '';

  const resumoTecnico = {
    sintomaObservado: primeiroTexto(c.resumoTecnicoIa?.sintomaObservado, classificacao.resumoTecnicoIa?.sintomaObservado,
      c.sintomaObservadoIa, c.sintomaObservado, classificacao.sintomaObservadoIa),
    impactoOperacional: primeiroTexto(c.resumoTecnicoIa?.impactoOperacional, classificacao.resumoTecnicoIa?.impactoOperacional,
      c.impactoOperacionalIa, c.impactoOperacional, classificacao.impactoOperacionalIa),
  };

  const anexosMapeados = (Array.isArray(c.anexos) ? c.anexos : []).map(mapearAnexoApi);
  const historicoMapeado = (Array.isArray(c.historicoMensagens) ? c.historicoMensagens
    : Array.isArray(c.mensagens) ? c.mensagens
    : Array.isArray(c.historico) ? c.historico : []).map(mapearMensagemApi);

  return {
    ...base,
    avisosCarregamento: c.avisosCarregamento || [],
    origem: c.origemFrontend || c.origem || 'TEXTO',
    statusRaw: c.status,
    prazoResolucao: c.prazoResolucao || null,
    prazoPrimeiraResposta: c.prazoPrimeiraResposta || null,
    slaMetaMinutos,
    sla: c.slaMetaFormatado || formatarSla(slaMetaMinutos),
    slaExcedido: Boolean(c.slaViolado),
    slaViolado: Boolean(c.slaViolado),
    slaTempoRestanteFormatado: c.slaTempoRestanteFormatado || null,
    classificadoPorIa: Boolean(c.classificadoPorIa || c.justificativaIa || classificacao.justificativa),
    justificativaIa: c.justificativaIa ?? c.justificativa ?? classificacao.justificativa ?? null,
    tituloGeradoIa: primeiroTexto(c.tituloGeradoIa, classificacao.tituloGeradoIa),
    resumoTecnicoIa: resumoTecnico,
    solicitante: {
      id: c.solicitanteId ?? (typeof clienteBruto === 'object' ? clienteBruto?.id : null),
      nome: clienteNome,
      email: clienteEmail,
      empresa: textoDe(c.empresa ?? (typeof clienteBruto === 'object' ? clienteBruto?.empresa : '')),
    },
    solicitanteNome: clienteNome,
    solicitanteEmail: clienteEmail,
    responsavel: {
      id: c.responsavelId ?? null,
      nome: textoDe(c.responsavel) || 'Não atribuído',
    },
    tecnicos: Array.isArray(c.tecnicos) ? c.tecnicos : (c.responsavelId != null ? [{ id: c.responsavelId, nome: textoDe(c.responsavel) }] : []),
    responsavelNome: Array.isArray(c.tecnicos) && c.tecnicos.length
      ? c.tecnicos.map(tecnico => tecnico.nome).join(', ')
      : textoDe(c.responsavel) || 'Não atribuído',
    empresa: textoDe(c.empresa ?? (typeof clienteBruto === 'object' ? clienteBruto?.empresa : '')),
    anexos: anexosMapeados,
    historico: historicoMapeado,
    historicoMensagens: historicoMapeado,
  };
}

/** Confirma somente as mensagens que ja foram carregadas na conversa. */
export async function marcarMensagensLidas(chamadoId, ultimaMensagemId, signal) {
  await api.put(`/chamados/${encodeURIComponent(chamadoId)}/mensagens/marcar-lidas`,
    { ultimaMensagemId }, { signal });
}

/** Envia uma mensagem para o chamado. */
export async function enviarMensagem(chamadoId, texto, { visivelApenasSuporte = false } = {}) {
  if (!chamadoId) throw new Error('Identificador do chamado não fornecido.');
  const textoLimpo = String(texto || '').trim();
  if (!textoLimpo) throw new Error('A mensagem não pode ser vazia.');

  const token = obterToken();
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  const idLimpo = encodeURIComponent(String(chamadoId).replace(/^#/, ''));

  try {
    const { data } = await api.post(
      `/chamados/${idLimpo}/mensagens`,
      { texto: textoLimpo, conteudo: textoLimpo, visivelApenasSuporte },
      { headers }
    );
    return mapearMensagemApi(data);
  } catch (error) {
    const status = error?.response?.status;
    if (status === 409 || status === 400) {
      throw new Error(error?.response?.data?.message || 'Chamados encerrados não aceitam novas mensagens.', { cause: error });
    }
    if (status === 403) {
      throw new Error('Você não tem permissão para enviar mensagens neste chamado.', { cause: error });
    }
    throw new Error(error?.response?.data?.message || 'Erro ao enviar mensagem. Tente novamente.', { cause: error });
  }
}

/** Carrega o anexo pela rota autenticada, para download ou visualização. */
export async function obterArquivoAnexo(anexoId, signal) {
  const token = obterToken();
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  let response;
  try {
    response = await api.get('/chamados/anexos/' + anexoId + '/download', { responseType: 'blob', headers, signal });
  } catch (erro) {
    let detalhe;
    try {
      const corpo = erro.response?.data;
      detalhe = corpo instanceof Blob ? JSON.parse(await corpo.text()) : corpo;
    } catch { /* Resposta sem corpo JSON. */ }
    const mensagem = erro.response?.status === 404
      ? 'Esta evidência está indisponível no armazenamento. Se for um upload antigo, peça ao administrador para migrá-lo em Configurações → Arquivos na máquina onde foi enviado. Caso contrário, solicite um novo envio ao suporte.'
      : detalhe?.message || detalhe?.mensagem || detalhe?.detail || 'Não foi possível baixar o arquivo. Tente novamente.';
    throw new Error(mensagem, { cause: erro });
  }
  return new Blob([response.data], { type: response.headers['content-type'] });
}

/** Baixa o arquivo do anexo com autorização Bearer no navegador. */
export async function baixarArquivoAnexo(anexoId, nomeArquivo) {
  const blob = await obterArquivoAnexo(anexoId);
  const url = window.URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = nomeArquivo || `anexo-${anexoId}`;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  setTimeout(() => window.URL.revokeObjectURL(url), 60000);
}

/** GET /chamados/{id} com suporte a busca simultânea de anexos e mensagens. */
export async function obterResumoChamado(id, { signal } = {}) {
  const { data } = await api.get('/chamados/' + encodeURIComponent(id), { signal });
  if (String(data?.id) !== String(id)) throw new Error('Resposta do chamado inválida.');
  return mapearDetalheChamadoApi(data);
}

/** Atualiza conversa e dados operacionais sem recarregar evidências. */
export async function obterAtualizacaoConversa(id, { signal } = {}) {
  return mapearDetalheChamadoApi(await carregarAtualizacaoConversa(api, id, { signal }));
}

export async function obterChamadoPorId(id, { signal } = {}) {
  if (id === undefined || id === null || String(id).trim() === '') {
    throw new Error('Chamado não informado.');
  }
  try {
    const token = obterToken();
    const headers = token ? { Authorization: `Bearer ${token}` } : {};
    const idLimpo = encodeURIComponent(String(id).replace(/^#/, ''));

    const [chamadoRes, anexosRes, mensagensRes] = await Promise.allSettled([
      api.get(`/chamados/${idLimpo}`, { headers, signal }),
      api.get(`/chamados/${idLimpo}/anexos`, { headers, signal }),
      api.get(`/chamados/${idLimpo}/mensagens`, { headers, signal }),
    ]);

    if (chamadoRes.status === 'rejected') {
      const error = chamadoRes.reason;
      const status = error?.response?.status;
      if (status === 404) throw new Error('Chamado não encontrado.', { cause: error });
      if (status === 403) throw new Error('Você não tem acesso a este chamado.', { cause: error });
      throw new Error(error?.response?.data?.message || 'Não foi possível carregar o chamado. Tente novamente.', { cause: error });
    }

    const chamadoData = chamadoRes.value.data;
    const anexosData = anexosRes.status === 'fulfilled' && Array.isArray(anexosRes.value.data)
      ? anexosRes.value.data
      : (Array.isArray(chamadoData.anexos) ? chamadoData.anexos : []);
    const mensagensData = mensagensRes.status === 'fulfilled' && Array.isArray(mensagensRes.value.data)
      ? mensagensRes.value.data
      : (Array.isArray(chamadoData.mensagens) ? chamadoData.mensagens : []);

    return mapearDetalheChamadoApi({
      ...chamadoData,
      anexos: anexosData,
      historicoMensagens: mensagensData,
    });
  } catch (error) {
    if (error.cause) throw error;
    const status = error?.response?.status;
    if (status === 404) throw new Error('Chamado não encontrado.', { cause: error });
    if (status === 403) throw new Error('Você não tem acesso a este chamado.', { cause: error });
    throw new Error(error?.message || 'Não foi possível carregar o chamado. Tente novamente.', { cause: error });
  }
}

export const criarChamado = criarChamadoApi;

export async function alterarStatus(id, novoStatus, motivoCancelamento) {
  try {
    const statusUpper = String(novoStatus || '').toUpperCase();
    const { data } = await api.patch(`/chamados/${id}/status`, {
      novoStatus: statusUpper,
      ...(statusUpper === 'CANCELADO' ? { motivoCancelamento: motivoCancelamento?.trim() } : {}),
    });
    return mapearDetalheChamadoApi(data);
  } catch (error) {
    throw new Error(
      error?.message || 'Falha ao alterar status do chamado.',
      { cause: error }
    );
  }
}

export async function resolverChamado(id, descricao, arquivos) {
  const texto = validarResolucao(descricao, arquivos);
  const form = new FormData();
  form.append('resolucao', new Blob([JSON.stringify({ descricao: texto })], { type: 'application/json' }));
  arquivos.forEach(a => form.append('arquivos', a));
  const { data } = await api.post('/chamados/' + encodeURIComponent(id) + '/resolver', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });
  if (data?.id !== id || data?.status !== 'RESOLVIDO')
    throw new Error('A API não confirmou a resolução. Atualize os detalhes antes de tentar novamente.');
  return mapearDetalheChamadoApi(data);
}

export async function listarResolucoesChamado(id, page, signal) {
  const { data } = await api.get('/chamados/' + encodeURIComponent(id) + '/resolucoes', { params: { page }, signal });
  const pagina = validarPaginaResolucoes(data);
  return { ...pagina, content: pagina.content.map(r => ({ ...r, anexos: r.anexos.map(mapearAnexoApi) })) };
}

export async function alterarPrioridade(id, novaPrioridade) {
  try {
    const prioridadeUpper = String(novaPrioridade || '').toUpperCase();
    const { data } = await api.patch(`/chamados/${id}/prioridade`, {
      novaPrioridade: prioridadeUpper,
    });
    return mapearDetalheChamadoApi(data);
  } catch (error) {
    throw new Error(
      error?.message || 'Falha ao alterar prioridade do chamado.',
      { cause: error }
    );
  }
}

export async function assumirChamado(id) {
  try {
    const { data } = await api.patch(`/chamados/${encodeURIComponent(id)}/assumir`);
    return mapearDetalheChamadoApi(data);
  } catch (erro) {
    throw new Error(erro?.response?.data?.message || erro?.message || 'Não foi possível assumir o chamado.', { cause: erro });
  }
}

export async function reabrirChamado(id) {
  try {
    const { data } = await api.post(`/chamados/${id}/reabrir`);
    return mapearDetalheChamadoApi(data);
  } catch (error) {
    throw new Error(
      error?.response?.data?.message || 'Falha ao reabrir o chamado.',
      { cause: error }
    );
  }
}

export async function avaliarAtendimento(id, notaAvaliacao, comentarioAvaliacao) {
  const { data } = await api.post('/chamados/' + id + '/avaliacao', { notaAvaliacao, comentarioAvaliacao });
  return mapearDetalheChamadoApi(data);
}

export async function alterarCategoria(id, novaCategoria, categoriaPersonalizada) {
  const { data } = await api.patch('/chamados/' + encodeURIComponent(id) + '/categoria', { novaCategoria, categoriaPersonalizada: novaCategoria === 'OUTRA' ? categoriaPersonalizada?.trim() : null });
  return mapearDetalheChamadoApi(data);
}
