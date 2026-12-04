import test from 'node:test';
import assert from 'node:assert/strict';
import { observarTriagens, avisoDasTriagens } from '../src/utils/avisosTriagem.js';

const id = '00000000-0000-4000-8000-000000000001';
const n = (numero, tipo = 'TRIAGEM_CONCLUIDA', lida = false) => ({
  id: numero, tipo, lida, chamadoId: id, titulo: 'Triagem concluída', mensagem: 'COB-TEST · Classificação atualizada.',
});
test('o histórico inicial não vira toast e uma triagem nova aparece somente uma vez', () => {
  const base = observarTriagens(null, [n(10)]);
  assert.deepEqual(base.novas, []);
  const atual = observarTriagens(base.estado, [n(11),n(10)]);
  assert.equal(atual.novas.length, 1);
  assert.equal(atual.novas[0].id, 11);
  assert.deepEqual(observarTriagens(atual.estado,[n(11),n(10)]).novas, []);
  const restaurado = JSON.parse(JSON.stringify(atual.estado));
  assert.deepEqual(observarTriagens(restaurado,[n(11)]).novas, []);
});
test('não avisa mensagens, mudanças comuns, notificações lidas ou IDs inválidos', () => {
  const base = observarTriagens(null, []);
  const atual = observarTriagens(base.estado, [n(1,'MENSAGEM'),n(2,'STATUS'),n(3,'TRIAGEM_CONCLUIDA',true),n(null)]);
  assert.deepEqual(atual.novas, []);
  assert.deepEqual(observarTriagens(atual.estado, [n(3)]).novas, []);
});
test('cancelamento, revisão e falha geram aviso; conclusão confirmada gera sucesso', () => {
  for (const tipo of ['TRIAGEM_REVISAO','TRIAGEM_CANCELADA','TRIAGEM_FALHOU']) {
    const aviso = avisoDasTriagens([n(3,tipo)]);
    assert.equal(aviso.tipo, 'aviso');
    assert.equal(aviso.destino, '/chamados/' + id);
  }
  assert.equal(avisoDasTriagens([n(3)]).tipo, 'sucesso');
  assert.equal(avisoDasTriagens([]), null);
});
test('um lote gera uma confirmação resumida e destinos inválidos vão para notificações', () => {
  const aviso = avisoDasTriagens([n(1),n(2,'TRIAGEM_REVISAO')]);
  assert.equal(aviso.tipo, 'aviso');
  assert.equal(aviso.destino, '/notificacoes');
  assert.match(aviso.titulo, /2 chamados/);
  assert.equal(avisoDasTriagens([{...n(1),chamadoId:'javascript:alert(1)'}]).destino, '/notificacoes');
});
test('resposta fora de ordem preserva notificações novas ainda não vistas e rejeita memória inválida', () => {
  let r = observarTriagens(null, [n(10)]);
  r = observarTriagens(r.estado, [n(12)]);
  const atrasada = observarTriagens(r.estado, [n(11),n(12)]);
  assert.deepEqual(atrasada.novas.map(x=>x.id), [11]);
  assert.deepEqual(observarTriagens({base:'invalida',vistos:[]},[n(1)]).novas, []);
});
