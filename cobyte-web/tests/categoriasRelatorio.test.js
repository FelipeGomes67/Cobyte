import test from 'node:test';
import assert from 'node:assert/strict';
import { getReportSummary } from '../src/utils/reportMetrics.js';

test('relatório separa defeitos visuais recorrentes dos erros funcionais', () => {
  const chamados = ['Defeito visual', 'Defeito visual', 'Erro Funcional', 'Erro Funcional']
    .map(category => ({ category, status: 'Aberto', priority: 'Baixa' }));
  assert.deepEqual(getReportSummary(chamados).categories, [
    { name: 'Defeito visual', count: 2 },
    { name: 'Erro Funcional', count: 2 },
  ]);
});
