import test from 'node:test';
import assert from 'node:assert/strict';
import { filtrarChamadosPorVisao, chamadosEmAndamento } from '../src/utils/listagemChamados.js';

const cliente = { id: 1, perfil: 'CLIENTE' };
const suporte = { id: 10, perfil: 'SUPORTE' };
const chamados = [
  { id: 'aberto-proprio', status: 'Aberto', solicitanteId: 1 },
  { id: 'aberto-colega', status: 'Em atendimento', solicitanteId: 2, tecnicos: [{ id: '10' }] },
  { id: 'resolvido-colega', status: 'Resolvido', solicitanteId: 2 },
  { id: 'fechado-proprio', status: 'Fechado', solicitanteId: 1, responsavelId: '10' },
  { id: 'cancelado-colega', status: 'Cancelado', solicitanteId: 2 },
  { id: 'aguardando', status: 'Aguardando solicitante', solicitanteId: 2 },
];
const ids = lista => lista.map(c => c.id);

test('histórico do cliente inclui encerrados de colegas da empresa, como os totais do dashboard', () => {
  assert.deepEqual(ids(filtrarChamadosPorVisao(chamados, cliente, 'history')),
    ['resolvido-colega', 'fechado-proprio', 'cancelado-colega']);
});
test('histórico do suporte inclui todos os encerrados da empresa, mesmo sem participação', () => {
  assert.deepEqual(ids(filtrarChamadosPorVisao(chamados, suporte, 'history')),
    ['resolvido-colega', 'fechado-proprio', 'cancelado-colega']);
});
test('meus chamados preserva o escopo pessoal e exclui os encerrados', () => {
  assert.deepEqual(ids(filtrarChamadosPorVisao(chamados, cliente, 'mine')), ['aberto-proprio']);
  assert.deepEqual(ids(filtrarChamadosPorVisao(chamados, suporte, 'mine')), ['aberto-colega']);
});
test('listagens da empresa e suporte exibem somente ativos, incluindo aguardando resposta', () => {
  const esperados = ['aberto-proprio', 'aberto-colega', 'aguardando'];
  assert.deepEqual(ids(chamadosEmAndamento(chamados)), esperados);
  assert.deepEqual(ids(filtrarChamadosPorVisao(chamados, suporte, 'all')), esperados);
});
test('sem usuário não há resultados pessoais e a entrada não é modificada', () => {
  const original = structuredClone(chamados);
  assert.deepEqual(filtrarChamadosPorVisao(chamados, null, 'mine'), []);
  filtrarChamadosPorVisao(chamados, suporte, 'history');
  chamadosEmAndamento(chamados);
  assert.deepEqual(chamados, original);
});
