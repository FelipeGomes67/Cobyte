import { getReportSummary, getMonthlyTrend } from './reportMetrics.js';
import { tecnicosDoChamado } from './filtroTecnicos.js';

const texto = valor => [...String(valor ?? '')].filter(c => c === '\n' || c === '\r' || c === '\t' || c.codePointAt(0) >= 32 && c.codePointAt(0) !== 127).join('');
export function prepararRelatorio({ tickets, empresa, inicio = '', fim = '', tecnico = 'Todos', ano, geradoEm = new Date() }) {
  if (!Array.isArray(tickets) || !empresa?.trim()) throw new Error('Empresa e dados do relatório são obrigatórios.');
  if (inicio && fim && inicio > fim) throw new Error('A data final deve ser igual ou posterior à inicial.');
  return {
    empresa: texto(empresa), inicio, fim, tecnico: texto(tecnico), ano, geradoEm: new Date(geradoEm).toISOString(),
    resumo: getReportSummary(tickets), evolucao: getMonthlyTrend(tickets, new Date(geradoEm), ano),
    chamados: tickets.map(t => ({
      protocolo: texto(t.protocolo || t.id), titulo: texto(t.titulo || t.title),
      prioridade: texto(t.prioridade || t.priority || 'A definir'), status: texto(t.status),
      categoria: texto(t.categoria || t.category), origem: ['VOZ', 'AUDIO_VOZ'].includes(t.origem) ? 'Voz' : 'Texto',
      abertura: texto(t.abertoEm || t.createdAt), conclusao: texto(t.canceladoEm || t.resolvidoEm || t.resolvedAt),
      solicitante: texto(typeof t.solicitante === 'string' ? t.solicitante : t.solicitante?.nome || t.requesterName),
      tecnicos: tecnicosDoChamado(t).map(x => x.nome).join(', '), sla: texto(t.slaTempoRestanteFormatado || 'Sem SLA'),
      nota: t.rating ?? t.notaAvaliacao ?? '',
    })),
  };
}
function celula(valor) {
  let v = texto(valor);
  // Aspas sozinhas não impedem a execução de fórmulas no Excel/LibreOffice.
  if (/^[\s\uFEFF]*[=+@-]/u.test(v)) v = "'" + v;
  return '"' + v.replaceAll('"', '""') + '"';
}
export function gerarCsvRelatorio(r) {
  const linhas = [
    ['Cobyte — Relatório de atendimento'], ['Empresa', r.empresa], ['Gerado em', r.geradoEm],
    ['Abertos de', r.inicio || 'Sem limite', 'Até', r.fim || 'Sem limite'], ['Técnico', r.tecnico], ['Ano do gráfico mensal', r.ano],
    ['Total de chamados', r.chamados.length], ['Nota média', r.resumo.rating ?? 'Sem avaliações'],
    ['Primeira resposta média (min)', r.resumo.firstResponseMinutes ?? 'Sem dados'], ['SLA cumprido (%)', r.resumo.slaPercent ?? 'Sem dados'], [],
    ['Protocolo', 'Título', 'Prioridade', 'Status', 'Categoria', 'Origem', 'Abertura', 'Conclusão', 'Solicitante', 'Técnicos', 'SLA', 'Nota'],
    ...r.chamados.map(t => [t.protocolo,t.titulo,t.prioridade,t.status,t.categoria,t.origem,t.abertura,t.conclusao,t.solicitante,t.tecnicos,t.sla,t.nota]),
    [], ['Evolução mensal', r.ano], ['Mês', 'Criados no mês', 'Resolvidos no mês', 'Cancelados no mês', 'Pendentes ao fim do mês'],
    ...r.evolucao.filter(m => m.available).map(m => [m.month,m.opened,m.resolved,m.canceled,m.pending ?? 'Sem histórico suficiente']),
  ];
  return '\uFEFF' + linhas.map(l => l.map(celula).join(';')).join('\r\n');
}
export function nomeRelatorio(r, extensao) {
  const empresa = r.empresa.normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[^a-z0-9]+/gi, '-').slice(0,60);
  return 'cobyte-relatorio-' + empresa + '-' + r.geradoEm.slice(0,10) + '.' + extensao;
}
export function baixarCsvRelatorio(r) {
  const url = URL.createObjectURL(new Blob([gerarCsvRelatorio(r)], { type: 'text/csv;charset=utf-8' }));
  const a = document.createElement('a'); a.href = url; a.download = nomeRelatorio(r, 'csv');
  document.body.append(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 30000);
}
