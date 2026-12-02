import test from 'node:test';
import assert from 'node:assert/strict';
import { excluirChamadosEmLote } from '../src/utils/exclusaoChamados.js';

const chamado = id => ({ id, protocolo: 'COB-' + id });
const falhaHttp = status => Object.assign(new Error('Falha de exclusão'), { response: { status, data: { mensagem: 'Falha ' + status } } });

test('exclui sequencialmente, sem duplicar IDs nem alterar a seleção original', async () => {
  const entrada = [chamado('a'), chamado('b'), chamado('a')];
  const original = structuredClone(entrada);
  const chamadas = [], progresso = [];
  let simultaneas = 0;
  const resultado = await excluirChamadosEmLote(entrada, async id => {
    assert.equal(++simultaneas, 1);
    chamadas.push(id);
    await Promise.resolve();
    simultaneas--;
    return { data: {} };
  }, valor => progresso.push(valor));
  assert.deepEqual(chamadas, ['a', 'b']);
  assert.deepEqual(entrada, original);
  assert.deepEqual(resultado.removidos.map(c => c.id), ['a', 'b']);
  assert.deepEqual(resultado.falhas, []);
  assert.deepEqual(progresso, [{ processados: 1, total: 2 }, { processados: 2, total: 2 }]);
});

test('preserva falhas individuais e os avisos retornados sem descartar os sucessos', async () => {
  const resultado = await excluirChamadosEmLote(['a', 'b', 'c', 'd'].map(chamado), async id => {
    if (id === 'b') throw falhaHttp(403);
    if (id === 'c') throw falhaHttp(500);
    return { data: { avisos: id === 'a' ? ['Arquivo local indisponível', null, ''] : [] } };
  });
  assert.deepEqual(resultado.removidos.map(c => c.id), ['a', 'd']);
  assert.deepEqual(resultado.falhas.map(c => [c.id, c.mensagem]), [['b', 'Falha 403'], ['c', 'Falha 500']]);
  assert.deepEqual(resultado.avisos, [{ ...chamado('a'), mensagem: 'Arquivo local indisponível' }]);
});

test('404 informa registro já ausente, sem contá-lo como exclusão realizada', async () => {
  const resultado = await excluirChamadosEmLote([chamado('a')], async () => { throw falhaHttp(404); });
  assert.deepEqual(resultado.removidos, [{ ...chamado('a'), jaAusente: true }]);
  assert.deepEqual(resultado.falhas, []);
});

for (const [nome, erro] of [['sessão expirada', falhaHttp(401)], ['rede indisponível', new Error('Sem conexão')], ['erro sem formato', null]]) {
  test('interrompe o lote com ' + nome + ' e mantém os restantes para nova tentativa', async () => {
    const chamadas = [];
    const resultado = await excluirChamadosEmLote(['a', 'b', 'c'].map(chamado), async id => {
      chamadas.push(id);
      if (id === 'b') throw erro;
    });
    assert.deepEqual(chamadas, ['a', 'b']);
    assert.deepEqual(resultado.removidos.map(c => c.id), ['a']);
    assert.deepEqual(resultado.falhas.map(c => c.id), ['b', 'c']);
    assert.match(resultado.falhas[1].mensagem, /Não processado/);
  });
}

test('valida toda a seleção antes de enviar qualquer exclusão', async () => {
  let chamadas = 0;
  for (const entrada of [null, {}, [chamado('a'), null], [chamado('a'), chamado(' ')], [chamado('a'), {}]]) {
    await assert.rejects(excluirChamadosEmLote(entrada, async () => { chamadas++; }), TypeError);
  }
  assert.equal(chamadas, 0);
  assert.deepEqual(await excluirChamadosEmLote([], async () => { chamadas++; }), { removidos: [], falhas: [], avisos: [] });
  assert.equal(chamadas, 0);
});
