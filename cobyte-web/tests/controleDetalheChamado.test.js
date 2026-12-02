import test from 'node:test';
import assert from 'node:assert/strict';
import { criarControleDetalheChamado } from '../src/utils/controleDetalheChamado.js';

test('resposta de leitura anterior ao cancelamento nao reabre o chamado', async () => {
  const controle = criarControleDetalheChamado('chamado:usuario:empresa');
  const leitura = controle.iniciarLeitura();
  let resolver;
  let estado = { status: 'ABERTO' };
  assert.equal(estado.status, 'ABERTO');
  const consulta = new Promise(resolve => { resolver = resolve; }).then(dados => {
    if (leitura.vigente()) estado = dados;
  });
  controle.invalidar();
  estado = { status: 'CANCELADO' };
  resolver({ status: 'ABERTO' });
  await consulta;
  assert.equal(estado.status, 'CANCELADO');
  assert.equal(leitura.signal.aborted, true);
});

test('nova consulta substitui a anterior sem bloquear uma reabertura legitima', () => {
  const controle = criarControleDetalheChamado('chamado');
  const antiga = controle.iniciarLeitura();
  controle.invalidar();
  const nova = controle.iniciarLeitura();
  assert.equal(antiga.vigente(), false);
  assert.equal(nova.vigente(), true);
  assert.equal(nova.signal.aborted, false);
});

test('navegacao ou troca de conta descarta resultados e erros da tela anterior', () => {
  const anterior = criarControleDetalheChamado('chamado:conta-a');
  const leitura = anterior.iniciarLeitura();
  anterior.encerrar();
  const atual = criarControleDetalheChamado('chamado:conta-b');
  assert.equal(leitura.vigente(), false);
  assert.equal(leitura.signal.aborted, true);
  assert.equal(anterior.ativo, false);
  assert.equal(atual.iniciarLeitura().vigente(), true);
});
