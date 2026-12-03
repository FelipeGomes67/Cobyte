const status = { 'Aberto': 'ABERTO', 'Em análise': 'EM_ANALISE', 'Em atendimento': 'EM_ATENDIMENTO', 'Aguardando solicitante': 'AGUARDANDO_CLIENTE', 'Resolvido': 'RESOLVIDO', 'Fechado': 'FECHADO', 'Cancelado': 'CANCELADO' };
const prioridades = { 'Crítica': 'CRITICA', 'Alta': 'ALTA', 'Média': 'MEDIA', 'Baixa': 'BAIXA', 'Melhoria': 'MELHORIA', 'A definir': 'A_DEFINIR', 'Cancelado': 'CANCELADO', 'Não aplicável': 'CANCELADO' };
export function parametrosListagem(url, visao) {
  let filtros = {};
  try {
    const valor = JSON.parse(url.get('filtros') || '{}');
    if (valor && typeof valor === 'object' && !Array.isArray(valor)) filtros = valor;
  } catch { /* URL antiga ou inválida volta aos filtros padrão. */ }
  const p = { visao, page: Math.max(0, (parseInt(url.get('pagina'), 10) || 1) - 1), size: 20, busca: (url.get('busca') || '').slice(0, 255) };
  for (const campo of ['responsavel', 'inicio', 'fim', 'sla', 'mensagem'])
    if (typeof filtros[campo] === 'string' && filtros[campo]) p[campo] = filtros[campo];
  if (visao === 'meus') delete p.responsavel;
  if (status[filtros.status]) p.status = status[filtros.status];
  if (prioridades[filtros.prioridade]) p.prioridade = prioridades[filtros.prioridade];
  if (['Voz', 'Texto'].includes(filtros.origem)) p.origem = filtros.origem === 'Voz' ? 'VOZ' : 'TEXTO';
  return p;
}
