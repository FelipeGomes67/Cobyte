import { setImmediate } from 'node:timers';
import test from 'node:test';
import assert from 'node:assert/strict';
import { acompanharConversa, carregarAtualizacaoConversa, mesclarAtualizacaoConversa } from '../src/utils/atualizacaoConversa.js';
import { criarControleDetalheChamado } from '../src/utils/controleDetalheChamado.js';

function ambiente(consultar) {
  let proximo = 0, visivel = true;
  const timers = new Map(), recebidos = [], erros = [];
  const controle = criarControleDetalheChamado('ticket:usuario:empresa');
  const acompanhamento = acompanharConversa({
    controle, consultar, aoReceber: dados => recebidos.push(dados), aoFalhar: e => erros.push(e),
    visivel: () => visivel,
    agendar: (fn, ms) => { assert.equal(ms, 3000); timers.set(++proximo, fn); return proximo; },
    cancelar: id => timers.delete(id),
  });
  return { ...acompanhamento, controle, timers, recebidos, erros,
    esconder: () => { visivel = false; }, mostrar: () => { visivel = true; },
    async tick() {
      const [id, fn] = timers.entries().next().value;
      timers.delete(id); fn();
      await new Promise(resolve => setImmediate(resolve));
    },
  };
}

test('mensagem do outro participante aparece no proximo ciclo mesmo apos a triagem', async () => {
  let mensagens = [{ id: 1, texto: 'Primeira' }];
  const a = ambiente(async () => ({ triagemStatus: 'CONCLUIDA', historico: [...mensagens] }));
  await a.tick();
  mensagens.push({ id: 2, texto: 'Resposta do suporte' });
  await a.tick();
  assert.deepEqual(a.recebidos.at(-1).historico.map(m => m.id), [1, 2]);
  assert.equal(a.timers.size, 1);
  a.encerrar();
});

test('aba oculta pausa consultas e voltar permite buscar imediatamente', async () => {
  let chamadas = 0;
  const a = ambiente(async () => ++chamadas);
  a.esconder(); await a.tick();
  assert.equal(chamadas, 0);
  a.mostrar(); await a.atualizar();
  assert.equal(chamadas, 1);
  a.encerrar();
});

test('falha temporaria preserva a conversa e a proxima consulta recupera automaticamente', async () => {
  let falhar = true;
  const a = ambiente(async () => {
    if (falhar) throw new Error('Sem conexao');
    return { historico: [{ id: 2 }] };
  });
  await a.tick();
  assert.equal(a.erros.length, 1); assert.equal(a.recebidos.length, 0);
  falhar = false; await a.tick();
  assert.equal(a.recebidos[0].historico[0].id, 2);
  a.encerrar();
});

test('envio confirmado invalida consulta antiga sem perder a mensagem e agenda leitura atual', async () => {
  let resolver, signalAntigo, chamadas = 0;
  const a = ambiente(signal => {
    chamadas++;
    if (chamadas === 1) {
      signalAntigo = signal;
      return new Promise(resolve => { resolver = resolve; });
    }
    return Promise.resolve({ historico: [{ id: 1 }, { id: 2 }] });
  });
  const pendente = a.atualizar();
  a.controle.invalidar();
  await a.atualizar(); // Pedido durante consulta nao cria outra em paralelo.
  assert.equal(chamadas, 1);
  resolver({ historico: [{ id: 1 }] });
  await pendente; await new Promise(resolve => setImmediate(resolve));
  assert.equal(signalAntigo.aborted, true);
  assert.equal(chamadas, 2);
  assert.deepEqual(a.recebidos, [{ historico: [{ id: 1 }, { id: 2 }] }]);
  a.encerrar();
});

test('sair do chamado ou trocar de sessao aborta leitura e impede atualizacao atrasada', async () => {
  let resolver, signal;
  const a = ambiente(s => { signal = s; return new Promise(resolve => { resolver = resolve; }); });
  const pendente = a.atualizar();
  a.encerrar(); a.controle.encerrar();
  resolver({ historico: [{ id: 99 }] }); await pendente;
  assert.equal(signal.aborted, true);
  assert.equal(a.recebidos.length, 0); assert.equal(a.erros.length, 0);
  assert.equal(a.timers.size, 0);
});

test('atualizacao busca dados e mensagens com cancelamento sem baixar anexos', async () => {
  const chamadas = [];
  const signal = new AbortController().signal;
  const cliente = { get: async (rota, opcoes) => {
    chamadas.push(rota); assert.equal(opcoes.signal, signal);
    return { data: rota.endsWith('/mensagens') ? [{ id: 7, texto: 'Nova' }] : { id: 'abc', status: 'EM_ATENDIMENTO' } };
  } };
  const dados = await carregarAtualizacaoConversa(cliente, 'abc', { signal });
  assert.deepEqual(chamadas, ['/chamados/abc', '/chamados/abc/mensagens']);
  assert.equal(dados.historicoMensagens[0].id, 7);
  assert.equal(dados.status, 'EM_ATENDIMENTO');
});

test('HTML, mensagens invalidas e resposta de outro chamado nao apagam a conversa', async () => {
  for (const [chamado, mensagens] of [
    [{ id: 'abc' }, '<html>tunel</html>'], ['<html>erro</html>', []],
    [{ id: 'outro' }, []], [{ id: 'abc' }, [null]],
  ]) {
    await assert.rejects(carregarAtualizacaoConversa({ get: async rota => ({
      data: rota.endsWith('/mensagens') ? mensagens : chamado,
    }) }, 'abc'), /inválida/);
  }
});

test('nova conversa preserva evidencias carregadas e aceita novo status e SLA', () => {
  const anexos = [{ id: 10 }];
  const anterior = { id: 'abc', anexos, historico: [{ id: 1 }], status: 'Aguardando solicitante' };
  const historico = [{ id: 1 }, { id: 2 }];
  const proximo = mesclarAtualizacaoConversa(anterior, {
    id: 'abc', anexos: [], historico, historicoMensagens: historico,
    status: 'Em atendimento', prazoResolucao: '2026-12-05T15:00:00',
  });
  assert.equal(proximo.anexos, anexos);
  assert.equal(proximo.status, 'Em atendimento');
  assert.equal(proximo.historico.length, 2);
  assert.equal(anterior.historico.length, 1);
});

test('mudanca de status e SLA aparece mesmo sem nenhuma mensagem nova', async () => {
  const historico = [{ id: 1 }];
  let dados = { status: 'Aguardando solicitante', historico, prazoResolucao: null };
  const a = ambiente(async () => dados);
  await a.tick();
  dados = { status: 'Em atendimento', historico, prazoResolucao: '2026-12-05T18:00:00' };
  await a.tick();
  assert.equal(a.recebidos.at(-1).status, 'Em atendimento');
  assert.equal(a.recebidos.at(-1).prazoResolucao, '2026-12-05T18:00:00');
  assert.equal(a.recebidos.at(-1).historico.length, 1);
  a.encerrar();
});
