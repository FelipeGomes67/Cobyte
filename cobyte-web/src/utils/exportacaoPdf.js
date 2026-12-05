import { jsPDF } from 'jspdf';
import { nomeRelatorio } from './exportacaoRelatorios.js';

// Somente texto é enviado ao PDF; nenhum HTML ou URL do chamado é executado.
export function gerarPdfRelatorio(r) {
  const doc = new jsPDF({ unit: 'mm', format: 'a4' });
  const margem = 16, largura = 178, limite = 277;
  let y = 19;
  // Helvetica cobre os caracteres portugueses; normaliza controles e símbolos incompatíveis.
  const seguro = valor => String(valor ?? '').replace(/\p{Cc}/gu,' ').replace(/[^\u0020-\u007e\u00a0-\u00ff]/gu,'?');
  function paragrafo(texto, tamanho = 10, negrito = false) {
    doc.setFont('helvetica', negrito ? 'bold' : 'normal'); doc.setFontSize(tamanho);
    const linhas = doc.splitTextToSize(seguro(texto), largura);
    const altura = tamanho * 0.48;
    for (const linha of linhas) {
      if (y + altura > limite) { doc.addPage(); y = 19; }
      doc.text(linha,margem,y); y += altura;
    }
    y += 2;
  }
  paragrafo('Cobyte | Relatório de atendimento',18,true);
  paragrafo(r.empresa,13,true);
  paragrafo('Gerado em: ' + new Date(r.geradoEm).toLocaleString('pt-BR'));
  paragrafo('Abertura: ' + (r.inicio || 'Sem limite') + ' até ' + (r.fim || 'Sem limite'));
  paragrafo('Técnico: ' + r.tecnico + ' | Ano da evolução mensal: ' + r.ano);
  y += 3;
  paragrafo('Indicadores do recorte',13,true);
  const n = v => v == null ? 'Sem dados' : Number(v).toLocaleString('pt-BR',{maximumFractionDigits:1});
  paragrafo('Chamados: ' + r.chamados.length + ' | Nota média: ' + (r.resumo.rating == null ? 'Sem avaliações' : n(r.resumo.rating) + ' / 5'));
  paragrafo('Primeira resposta média: ' + (r.resumo.firstResponseMinutes == null ? 'Sem dados' : n(r.resumo.firstResponseMinutes) + ' min') + ' | SLAs cumpridos: ' + (r.resumo.slaPercent == null ? 'Sem dados' : n(r.resumo.slaPercent) + '%'));
  for (const [titulo,itens] of [['Categorias',r.resumo.categories],['Prioridades',r.resumo.priorities]]) {
    paragrafo(titulo,12,true);
    for (const item of itens.filter(i => i.count)) paragrafo(item.name + ': ' + item.count);
  }
  paragrafo('Evolução mensal - ' + r.ano,12,true);
  for (const m of r.evolucao.filter(m => m.available)) paragrafo(m.month + ': ' + m.opened + ' criados | ' + m.resolved + ' resolvidos | ' + m.canceled + ' cancelados | ' + (m.pending ?? 'Sem histórico suficiente') + ' pendentes ao fim do mês');
  paragrafo('Chamados incluídos no relatório',13,true);
  if (!r.chamados.length) paragrafo('Nenhum chamado encontrado com os filtros selecionados.');
  const data = valor => {
    if (!valor) return 'Não informado';
    const d = new Date(valor);
    return Number.isNaN(d.getTime()) ? 'Não informado' : d.toLocaleString('pt-BR');
  };
  for (const t of r.chamados) {
    if (y > limite - 40) { doc.addPage(); y = 19; }
    paragrafo(t.protocolo + ' | ' + t.titulo,11,true);
    paragrafo(t.prioridade + ' | ' + t.status + ' | ' + t.categoria + ' | ' + t.origem);
    paragrafo('Abertura: ' + data(t.abertura) + (t.conclusao ? ' | Conclusão: ' + data(t.conclusao) : ''));
    paragrafo('Solicitante: ' + t.solicitante + ' | Técnicos: ' + (t.tecnicos || 'Não atribuído'));
    paragrafo('SLA: ' + t.sla + ' | Nota: ' + (t.nota === '' ? 'Sem avaliação' : t.nota));
    y += 3;
  }
  const paginas = doc.getNumberOfPages();
  for (let i=1;i<=paginas;i++) {
    doc.setPage(i); doc.setFontSize(9); doc.setTextColor(100);
    doc.text(i + ' / ' + paginas,194,289,{align:'right'});
  }
  return doc;
}
export function baixarPdfRelatorio(r) { gerarPdfRelatorio(r).save(nomeRelatorio(r,'pdf')); }
