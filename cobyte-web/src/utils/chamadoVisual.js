// Paleta unica para badges, legendas e graficos de chamados.
export const STATUS_VISUAL = {
  ABERTO: { nome: 'Aberto', cor: '#2563eb', texto: '#1d4ed8', fundo: '#eff6ff' },
  EM_ANALISE: { nome: 'Em análise', cor: '#7c3aed', texto: '#6d28d9', fundo: '#f5f3ff' },
  EM_ATENDIMENTO: { nome: 'Em atendimento', cor: '#d97706', texto: '#92400e', fundo: '#fffbeb' },
  AGUARDANDO_SOLICITANTE: { nome: 'Aguardando solicitante', cor: '#0891b2', texto: '#0e7490', fundo: '#ecfeff' },
  RESOLVIDO: { nome: 'Resolvido', cor: '#16a34a', texto: '#166534', fundo: '#f0fdf4' },
  FECHADO: { nome: 'Fechado', cor: '#64748b', texto: '#475569', fundo: '#f1f5f9' },
  CANCELADO: { nome: 'Cancelado', cor: '#dc2626', texto: '#b91c1c', fundo: '#fef2f2' },
};

// CSS e componentes React compartilham a mesma fonte de cores.
export const CORES_STATUS_CSS = Object.fromEntries(Object.entries(STATUS_VISUAL).flatMap(([codigo, visual]) => {
  const prefixo = '--status-' + codigo.toLowerCase().replaceAll('_', '-');
  return [[prefixo, visual.cor], [prefixo + '-texto', visual.texto], [prefixo + '-fundo', visual.fundo]];
}));

export const PRIORIDADE_VISUAL = {
  CRITICA: { nome: 'Crítica', cor: '#991b1b', fundo: '#fecaca' },
  ALTA: { nome: 'Alta', cor: '#9a3412', fundo: '#fed7aa' },
  MEDIA: { nome: 'Média', cor: '#713f12', fundo: '#fef08a' },
  BAIXA: { nome: 'Baixa', cor: '#075985', fundo: '#e0f2fe' },
  MELHORIA: { nome: 'Melhoria', cor: '#581c87', fundo: '#f3e8ff' },
  CANCELADO: STATUS_VISUAL.CANCELADO,
};

export function normalizarCodigo(valor) {
  return String(valor ?? '').normalize('NFD').replace(/[̀-ͯ]/g, '')
    .trim().toUpperCase().replace(/\s+/g, '_');
}

export function obterVisualChamado(valor, tipo = 'status') {
  let chave = normalizarCodigo(valor);
  if (tipo === 'status') {
    if (chave === 'EM_ANDAMENTO') chave = 'EM_ATENDIMENTO';
    if (chave === 'AGUARDANDO_CLIENTE') chave = 'AGUARDANDO_SOLICITANTE';
  } else if (chave === 'NAO_APLICAVEL') return { nome: 'Não aplicável', cor: '#475569', fundo: '#f1f5f9' };
  else if (chave === 'URGENTE') chave = 'ALTA';
  const paleta = tipo === 'prioridade' ? PRIORIDADE_VISUAL : STATUS_VISUAL;
  return paleta[chave] || {
    nome: valor || (tipo === 'prioridade' ? 'Sem prioridade' : 'Não informado'),
    cor: '#475569', fundo: '#f1f5f9',
  };
}
