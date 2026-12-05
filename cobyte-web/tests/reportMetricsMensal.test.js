import test from 'node:test';
import assert from 'node:assert/strict';
import { getMonthlyTrend, getMonthlyTotals } from '../src/utils/reportMetrics.js';
const now = new Date('2026-04-15T12:00:00-03:00');
const event = (status, anterior, alteradoEm) => ({ status, anterior, alteradoEm });

test('pendentes incluem aberturas de meses e anos anteriores', () => {
  const t = getMonthlyTrend([{ createdAt: '2025-12-20', status: 'Aberto' }], now, 2026);
  assert.equal(t[0].opened, 0); assert.equal(t[0].pending, 1);
  assert.equal(t[2].pending, 1);
  assert.equal(t[4].available, false); assert.equal(t[4].pending, null);
});

test('resolver em outro mes reduz o saldo sem gerar numero negativo', () => {
  const t = getMonthlyTrend([{ createdAt: '2025-12-20', status: 'Resolvido', resolvedAt: '2026-02-02' }], now, 2026);
  assert.equal(t[0].pending, 1);
  assert.equal(t[1].opened, 0); assert.equal(t[1].resolved, 1); assert.equal(t[1].pending, 0);
});

test('cancelamentos possuem serie propria e nao contam como resolucao', () => {
  const t = getMonthlyTrend([{ createdAt: '2026-01-01', status: 'Cancelado', canceladoEm: '2026-02-02' }], now, 2026);
  assert.equal(t[0].pending, 1);
  assert.equal(t[1].canceled, 1); assert.equal(t[1].resolved, 0); assert.equal(t[1].pending, 0);
});

test('reabertura retorna ao saldo do mes certo sem apagar a resolucao anterior', () => {
  const t = getMonthlyTrend([{ createdAt: '2026-01-01', status: 'Em atendimento', historicoStatus: [
    event('RESOLVIDO', 'EM_ATENDIMENTO', '2026-02-01T10:00:00'),
    event('EM_ATENDIMENTO', 'RESOLVIDO', '2026-03-01T10:00:00'),
  ] }], now, 2026);
  assert.equal(t[0].pending, 1); assert.equal(t[1].resolved, 1);
  assert.equal(t[1].pending, 0); assert.equal(t[2].pending, 1); assert.equal(t[3].pending, 1);
  assert.equal(getMonthlyTotals(t).pending, 1);
});

test('varias resolucoes do mesmo chamado no mes contam uma vez e fechar nao resolve novamente', () => {
  const t = getMonthlyTrend([{ createdAt: '2026-01-01', status: 'Fechado', historicoStatus: [
    event('RESOLVIDO', 'EM_ATENDIMENTO', '2026-02-01T10:00:00'),
    event('EM_ATENDIMENTO', 'RESOLVIDO', '2026-02-02T10:00:00'),
    event('RESOLVIDO', 'EM_ATENDIMENTO', '2026-02-03T10:00:00'),
    event('FECHADO', 'RESOLVIDO', '2026-03-01T10:00:00'),
  ] }], now, 2026);
  assert.equal(t[1].resolved, 1); assert.equal(t[2].resolved, 0); assert.equal(t[2].pending, 0);
});

test('registro legado sem data de encerramento nao inventa saldo historico', () => {
  const t = getMonthlyTrend([{ createdAt: '2026-01-01', status: 'Cancelado' }], now, 2026);
  assert.equal(t[0].pending, null); assert.equal(t[0].canceled, 0);
  assert.equal(t[3].pending, 0);
});

test('datas locais de Brasilia preservam o mes e o resumo nao soma estoques', () => {
  const t = getMonthlyTrend([{ createdAt: '2026-01-31T23:59:59', status: 'Aberto' }], now, 2026);
  assert.equal(t[0].opened, 1); assert.equal(t[1].opened, 0);
  assert.equal(getMonthlyTotals(t).pending, 1);
  const future = getMonthlyTrend([], now, 2027);
  assert.ok(future.every(m => !m.available));
});

test('filtros sao respeitados sem incluir registros fora do recorte', () => {
  const t = getMonthlyTrend([], now, 2026);
  assert.equal(getMonthlyTotals(t).opened, 0); assert.equal(getMonthlyTotals(t).pending, 0);
});
