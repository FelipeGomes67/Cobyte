import { obterVisualChamado } from './chamadoVisual.js';
export const REPORT_CATEGORIES = ['Indisponibilidade', 'Integração', 'Acesso', 'Defeito visual', 'Dúvida', 'Segurança', 'Outros'];
export const REPORT_PRIORITIES = ['Crítica', 'Alta', 'Média', 'Baixa', 'Melhoria', 'Cancelado', 'Não aplicável', 'Sem prioridade']
  .map(name => ({ name, color: obterVisualChamado(name, 'prioridade').cor }));

function normalize(value) {
  return String(value ?? '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .trim()
    .toLowerCase();
}

function isImprovement(ticket) {
  const explicitType = [ticket.type, ticket.ticketType, ticket.requestType, ticket.kind]
    .map(normalize)
    .join(' ');
  const searchableText = [ticket.category, ticket.title, ticket.description]
    .map(normalize)
    .join(' ');
  return /melhoria|reuniao|alinhamento|sugestao/.test(`${explicitType} ${searchableText}`);
}

export function getPriorityGroup(ticket) {
  if (normalize(ticket.statusRaw || ticket.status) === 'cancelado' || normalize(ticket.priority) === 'cancelado') return 'Cancelado';
  if (ticket.foraDoEscopo || normalize(ticket.priority) === 'nao aplicavel') return 'Não aplicável';
  if (isImprovement(ticket)) return 'Melhoria';
  const priority = normalize(ticket.priority);
  if (priority === 'critica') return 'Crítica';
  // O registro legado permanece intacto; apenas a visualização o agrupa em Alta.
  if (priority === 'alta' || priority === 'urgente') return 'Alta';
  if (priority === 'media') return 'Média';
  if (priority === 'baixa') return 'Baixa';
  return 'Sem prioridade';
}

export function average(values) {
  return values.length ? values.reduce((sum, value) => sum + value, 0) / values.length : null;
}

// Escala do eixo: começa em zero, usa passos inteiros (1, 2, 5, 10, 20, 50...)
// e termina em um múltiplo do passo >= maior valor. As barras usam o mesmo axisMax.
export function getAxisScale(maxValue, targetIntervals = 4) {
  const safeMax = Math.max(1, Math.ceil(Number.isFinite(maxValue) ? maxValue : 0));
  const rough = Math.max(1, safeMax / targetIntervals);
  const magnitude = 10 ** Math.floor(Math.log10(rough));
  const normalized = rough / magnitude;
  const base = normalized <= 1 ? 1 : normalized <= 2 ? 2 : normalized <= 5 ? 5 : 10;
  const step = base * magnitude;
  const axisMax = Math.ceil(safeMax / step) * step;
  const ticks = [];
  for (let value = 0; value <= axisMax; value += step) ticks.push(value);
  return { axisMax, step, ticks };
}

export function getReportSummary(tickets) {
  const ratings = tickets.map(ticket => ticket.rating).filter(value => Number.isFinite(value));
  const firstResponses = tickets.map(ticket => ticket.firstResponseMinutes).filter(value => Number.isFinite(value) && value >= 0);
  const slaEvaluated = tickets.filter(t => ['Resolvido', 'Fechado'].includes(t.status) && ['CUMPRIDO','VIOLADO'].includes(t.slaStatus));
  const slaMet = slaEvaluated.filter(t => t.slaStatus === 'CUMPRIDO');
  const categoryCounts = new Map();
  tickets.forEach(ticket => {
    const name = String(ticket.category || ticket.categoria || 'Não informada').trim();
    const key = normalize(name);
    const atual = categoryCounts.get(key) || { name, count: 0 };
    atual.count++;
    categoryCounts.set(key, atual);
  });
  const ordenadas = [...categoryCounts.values()]
    .sort((a,b) => b.count - a.count || a.name.localeCompare(b.name, 'pt-BR'));
  // Preserva as categorias recorrentes; reúne ocorrências isoladas e a cauda em Outros.
  const principais = ordenadas.filter(item => item.count > 1 && normalize(item.name) !== 'outros').slice(0, 5);
  const mantidas = new Set(principais.map(item => normalize(item.name)));
  const outros = ordenadas.filter(item => !mantidas.has(normalize(item.name)))
    .reduce((total,item) => total + item.count, 0);
  const categorias = [...principais, ...(outros ? [{ name: 'Outros', count: outros }] : [])];
  // Cada chamado cai em exatamente um grupo de prioridade (a soma dos grupos = total de chamados).
  const priorityCounts = new Map(REPORT_PRIORITIES.map(priority => [priority.name, 0]));
  tickets.forEach(ticket => {
    const group = getPriorityGroup(ticket);
    priorityCounts.set(group, priorityCounts.get(group) + 1);
  });
  return {
    rating: average(ratings),
    ratingCount: ratings.length,
    firstResponseMinutes: average(firstResponses),
    firstResponseCount: firstResponses.length,
    slaPercent: slaEvaluated.length ? Math.round((slaMet.length / slaEvaluated.length) * 100) : null,
    slaCount: slaEvaluated.length,
    categories: categorias,
    priorities: REPORT_PRIORITIES.map(priority => ({ ...priority, count: priorityCounts.get(priority.name) })),
  };
}

export function getReportYears(now = new Date()) {
  const { year } = getCalendarParts(now);
  return [year, year - 1];
}

function getCalendarParts(value) {
  if (typeof value === 'string') {
    const dateOnly = value.match(/^(\d{4})-(\d{2})-\d{2}(?:T\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?)?$/);
    if (dateOnly) return { year: Number(dateOnly[1]), month: Number(dateOnly[2]) - 1 };
  }

  const date = value instanceof Date ? value : new Date(value);
  if (!Number.isFinite(date.getTime())) return { year: 0, month: 0 };
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: 'America/Sao_Paulo',
    year: 'numeric',
    month: 'numeric',
  }).formatToParts(date);
  return {
    year: Number(parts.find(part => part.type === 'year')?.value),
    month: Number(parts.find(part => part.type === 'month')?.value) - 1,
  };
}

const TERMINAL = new Set(['RESOLVIDO', 'FECHADO', 'CANCELADO']);
const STATUS = new Set(['ABERTO', 'EM_ANALISE', 'EM_ATENDIMENTO', 'AGUARDANDO_CLIENTE', 'AGUARDANDO_SOLICITANTE', ...TERMINAL]);
const statusCode = value => normalize(value).replaceAll(' ', '_').toUpperCase();
const monthKey = value => {
  if (!value) return null;
  const p = getCalendarParts(value);
  return p.year ? p.year * 12 + p.month : null;
};

export function getMonthlyTrend(tickets, now = new Date(), selectedYear = null) {
  const current = getCalendarParts(now);
  const currentKey = current.year * 12 + current.month;
  const year = selectedYear ?? current.year;
  const snapshots = (Array.isArray(tickets) ? tickets : []).map(t => {
    const created = monthKey(t.createdAt || t.abertoEm);
    const status = statusCode(t.statusRaw || t.status);
    const events = (Array.isArray(t.historicoStatus) ? t.historicoStatus : [])
      .filter(e => STATUS.has(statusCode(e.status)) && monthKey(e.alteradoEm) != null)
      .map(e => ({ ...e, status: statusCode(e.status), key: monthKey(e.alteradoEm) }));
    // Datas legadas complementam transições ausentes; não inventam datas de encerramento.
    if (TERMINAL.has(status)) {
      const at = status === 'CANCELADO' ? t.canceladoEm : t.resolvedAt || t.resolvidoEm;
      const terminal = status === 'CANCELADO' ? 'CANCELADO' : 'RESOLVIDO';
      if (monthKey(at) != null && !events.some(e => e.status === terminal)) {
        events.push({ status: terminal, anterior: 'ABERTO', alteradoEm: at, key: monthKey(at) });
      }
    }
    events.sort((a, b) => String(a.alteradoEm).localeCompare(String(b.alteradoEm)));
    const first = events[0];
    const initial = first && STATUS.has(statusCode(first.anterior)) ? statusCode(first.anterior) : 'ABERTO';
    return { created, status, events, initial,
      unknownBefore: first ? TERMINAL.has(initial) ? first.key : null
        : TERMINAL.has(status) ? currentKey : null };
  }).filter(t => t.created != null);

  return Array.from({ length: 12 }, (_, index) => {
    const key = year * 12 + index;
    const available = key <= currentKey;
    let opened = 0, resolved = 0, canceled = 0, pending = 0, unknown = false;
    if (available) for (const t of snapshots) {
      if (t.created > key) continue;
      if (t.created === key) opened++;
      if (t.events.some(e => e.key === key && e.status === 'RESOLVIDO')) resolved++;
      if (t.events.some(e => e.key === key && e.status === 'CANCELADO')) canceled++;
      let state = t.initial;
      for (const e of t.events) if (e.key <= key) state = e.status;
      if (key === currentKey) state = t.status;
      if (t.unknownBefore != null && key < t.unknownBefore) unknown = true;
      else if (!TERMINAL.has(state)) pending++;
    }
    return {
      month: new Intl.DateTimeFormat('pt-BR', { month: 'short', timeZone: 'UTC' })
        .format(new Date(Date.UTC(year, index, 1))).replace(/\.$/, ''),
      year, available,
      opened: available ? opened : null, resolved: available ? resolved : null,
      canceled: available ? canceled : null, pending: available && !unknown ? pending : null,
    };
  });
}

export function getMonthlyTotals(trend) {
  const months = trend.filter(m => m.available);
  return {
    opened: months.reduce((n, m) => n + (m.opened || 0), 0),
    resolved: months.reduce((n, m) => n + (m.resolved || 0), 0),
    canceled: months.reduce((n, m) => n + (m.canceled || 0), 0),
    pending: months.at(-1)?.pending ?? null,
  };
}
