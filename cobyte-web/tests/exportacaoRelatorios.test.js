import test from 'node:test';
import assert from 'node:assert/strict';
import { prepararRelatorio, gerarCsvRelatorio, nomeRelatorio } from '../src/utils/exportacaoRelatorios.js';
import { gerarPdfRelatorio } from '../src/utils/exportacaoPdf.js';

const chamado = { id: 'abc', protocolo: 'COB-123', titulo: 'Falha na transferência', status: 'Fechado', prioridade: 'Alta',
  categoria: 'Erro Funcional', origem: 'TEXTO', createdAt: '2026-12-01T10:00:00', resolvedAt: '2026-12-01T11:00:00',
  solicitante: 'Maria', tecnicos: [{ id: 8, nome: 'João' }], rating: 5, slaStatus: 'CUMPRIDO' };
function relatorio(tickets = [chamado]) {
  return prepararRelatorio({ tickets, empresa: 'Empresa demonstração', inicio: '2026-12-01', fim: '2026-12-04',
    tecnico: 'João', ano: 2026, geradoEm: '2026-12-04T12:00:00Z' });
}
test('exportação usa somente o recorte recebido e registra filtros e geração', () => {
  const r = relatorio();
  const csv = gerarCsvRelatorio(r);
  assert.equal(r.chamados.length, 1);
  for (const esperado of ['Empresa demonstração','2026-12-01','2026-12-04','2026-12-04T12:00:00.000Z','João','COB-123','Falha na transferência'])
    assert.ok(csv.includes(esperado));
  assert.equal(csv.codePointAt(0), 0xFEFF);
  assert.equal(r.resumo.rating, 5);
  assert.match(nomeRelatorio(r,'csv'), /^cobyte-relatorio-Empresa-demonstracao-2026-12-04.csv$/);
});
test('CSV neutraliza fórmulas e mantém aspas e quebras dentro da célula', () => {
  for (const titulo of ['=HYPERLINK("https://exemplo.invalid")',' +SUM(1;1)','\t@SUM(1;1)','-1+2']) {
    const csv = gerarCsvRelatorio(relatorio([{...chamado,titulo}]));
    assert.ok(csv.includes('"' + "'" + titulo.replaceAll('"','""') + '"'));
  }
  const csv = gerarCsvRelatorio(relatorio([{...chamado,titulo:'Linha 1; "texto"\nLinha 2'}]));
  assert.ok(csv.includes('"Linha 1; ""texto""\nLinha 2"'));
});
test('PDF tem páginas numeradas, não perde chamados e suporta relatório vazio', () => {
  const r = relatorio(Array.from({length:70},(_,i)=>({...chamado,protocolo:'COB-'+i,titulo:'Falha com acentuação e descrição longa '.repeat(7)})));
  const pdf = gerarPdfRelatorio(r);
  assert.ok(pdf.getNumberOfPages()>1);
  const conteudo = pdf.output();
  assert.match(conteudo,/^%PDF-/);
  assert.ok(conteudo.includes('COB-0'));
  assert.ok(conteudo.includes('COB-69'));
  assert.ok(gerarPdfRelatorio(relatorio([])).getNumberOfPages()>=1);
});
test('recusa período invertido e empresa ausente em vez de gerar arquivo ambíguo', () => {
  assert.throws(()=>prepararRelatorio({tickets:[],empresa:'Empresa',inicio:'2026-12-04',fim:'2026-12-01'}));
  assert.throws(()=>prepararRelatorio({tickets:[],empresa:''}));
});
