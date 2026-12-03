import test from 'node:test';
import { setImmediate } from 'node:timers';
import assert from 'node:assert/strict';
import { criarCacheRecursos } from '../src/utils/cacheRecursos.js';
import { parametrosListagem } from '../src/utils/consultaChamados.js';

test('deduplica consultas, preserva dados em erro e separa empresas e sessões', async () => {
  const cache = criarCacheRecursos();
  let concluir, chamadas = 0;
  const buscar = () => { chamadas++; return new Promise(resolve => { concluir = resolve; }); };
  const a = cache.carregar('1:SUPORTE:3|lista', buscar);
  const b = cache.carregar('1:SUPORTE:3|lista', buscar);
  await Promise.resolve();
  assert.equal(chamadas, 1);
  concluir({ total: 8 }); await Promise.all([a,b]);
  assert.equal(cache.ler('1:SUPORTE:3|lista').data.total, 8);
  assert.equal(cache.ler('2:SUPORTE:4|lista').data, null);
  await cache.carregar('1:SUPORTE:3|lista', () => Promise.reject(new Error('Sem conexão')));
  assert.equal(cache.ler('1:SUPORTE:3|lista').data.total, 8);
  assert.equal(cache.ler('1:SUPORTE:3|lista').error, 'Sem conexão');
});

test('mudança durante uma consulta descarta resposta velha e agenda leitura nova', async () => {
  const cache = criarCacheRecursos();
  const resolvers = [];
  const buscar = () => new Promise(resolve => resolvers.push(resolve));
  const sair = cache.assinar('sessao|lista', () => {});
  const consulta = cache.carregar('sessao|lista', buscar);
  cache.invalidar('sessao|');
  await Promise.resolve();
  resolvers[0]('antigo'); await consulta;
  assert.equal(resolvers.length, 2);
  assert.equal(cache.ler('sessao|lista').data, null);
  resolvers[1]('novo');
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(cache.ler('sessao|lista').data, 'novo');
  sair();
});

test('URL preserva paginação e traduz todos os filtros sem aceitar empresa externa', () => {
  const url = new URLSearchParams({ pagina: '3', busca: 'COB-', filtros: JSON.stringify({
    status: 'Em atendimento', prioridade: 'Alta', origem: 'Voz', responsavel: 'id:15',
    inicio: '2026-12-01', fim: '2026-12-03', sla: '1', mensagem: 'sim', empresaId: 999,
  }) });
  assert.deepEqual(parametrosListagem(url, 'ativos'), {
    visao: 'ativos', page: 2, size: 20, busca: 'COB-', responsavel: 'id:15',
    inicio: '2026-12-01', fim: '2026-12-03', sla: '1', mensagem: 'sim',
    status: 'EM_ATENDIMENTO', prioridade: 'ALTA', origem: 'VOZ',
  });
  assert.deepEqual(parametrosListagem(new URLSearchParams('pagina=-4&filtros=%7B'), 'ativos'),
    { visao: 'ativos', page: 0, size: 20, busca: '' });
});

test('meus chamados ignora filtro oculto de responsável vindo de URL antiga', () => {
  const url = new URLSearchParams({ filtros: JSON.stringify({ responsavel: 'id:99' }) });
  assert.equal(parametrosListagem(url, 'meus').responsavel, undefined);
});

test('recupera falha transitória sem depender de uma alteração nova no banco', async () => {
  const cache = criarCacheRecursos();
  let falhar = true;
  const sair = cache.assinar('sessao|lista', () => {});
  const buscar = () => { if (falhar) throw new Error('503'); return Promise.resolve('recuperado'); };
  await cache.carregar('sessao|lista', buscar);
  assert.equal(cache.ler('sessao|lista').error, '503');
  falhar = false;
  cache.repetirFalhas('sessao|');
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(cache.ler('sessao|lista').data, 'recuperado');
  assert.equal(cache.ler('sessao|lista').error, null);
  sair();
});
