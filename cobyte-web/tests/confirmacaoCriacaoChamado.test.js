import test from 'node:test';
import assert from 'node:assert/strict';
import { registrarChamadoEConfirmar } from '../src/utils/confirmacaoCriacaoChamado.js';

const criado = { id: '376c9f9b-6136-4afe-8378-fac8c3430c05', protocolo: 'COB-TESTE', status: 'ABERTO' };

test('aguarda a API antes de confirmar e abrir o detalhe do chamado registrado', async () => {
  let confirmar;
  const eventos = [];
  const dados = { descricao: 'Falha na operação', arquivos: ['evidencia'] };
  const processo = registrarChamadoEConfirmar({
    dados, criar: entrada => { assert.equal(entrada, dados); return new Promise(resolve => { confirmar = resolve; }); },
    notificar: aviso => eventos.push(['toast', aviso]), navegar: (...args) => eventos.push(['navegacao', ...args]),
  });
  assert.deepEqual(eventos, []);
  confirmar(criado);
  assert.equal(await processo, criado);
  assert.equal(eventos[0][0], 'toast');
  assert.equal(eventos[0][1].tipo, 'sucesso');
  assert.match(eventos[0][1].mensagem, /COB-TESTE/);
  assert.deepEqual(eventos[1], ['navegacao', '/chamados/' + criado.id, { replace: true }]);
});

test('falha de envio preserva o formulario sem anunciar sucesso ou mudar de pagina', async () => {
  const eventos = [];
  const falha = new Error('Serviço indisponível');
  await assert.rejects(registrarChamadoEConfirmar({ criar: async () => { throw falha; },
    notificar: () => eventos.push('toast'), navegar: () => eventos.push('navegacao') }), falha);
  assert.deepEqual(eventos, []);
});

test('resposta HTML ou sem UUID nao gera toast de sucesso nem rota invalida', async () => {
  for (const resposta of ['<html>túnel</html>', {}, { id: '../admin' }, { id: 123 }]) {
    const eventos = [];
    await assert.rejects(registrarChamadoEConfirmar({ criar: async () => resposta,
      notificar: () => eventos.push('toast'), navegar: () => eventos.push('navegacao') }), /Confira a listagem/);
    assert.deepEqual(eventos, []);
  }
});

test('cancelamento automatico abre detalhes com aviso sobre a decisao da triagem', async () => {
  let aviso, destino;
  await registrarChamadoEConfirmar({ criar: async () => ({ ...criado, status: 'CANCELADO' }),
    notificar: dados => { aviso = dados; }, navegar: caminho => { destino = caminho; } });
  assert.equal(aviso.tipo, 'aviso');
  assert.match(aviso.mensagem, /cancelado pela triagem/);
  assert.equal(destino, '/chamados/' + criado.id);
});

test('resposta atrasada apos sair do formulario nao forca navegacao nem notificacao', async () => {
  const eventos = [];
  await registrarChamadoEConfirmar({ criar: async () => criado, ativo: () => false,
    notificar: () => eventos.push('toast'), navegar: () => eventos.push('navegacao') });
  assert.deepEqual(eventos, []);
});
