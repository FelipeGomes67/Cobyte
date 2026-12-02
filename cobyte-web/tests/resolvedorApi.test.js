import test from 'node:test';
import assert from 'node:assert/strict';
import { CHAVE_API_ATIVA, listarUrlsApi, criarResolvedorApi, falhaDeDisponibilidade, podeRepetirConsulta, urlComApi } from '../src/utils/resolvedorApi.js';

const A = 'https://tunel-a.devtunnels.ms';
const B = 'https://tunel-b.devtunnels.ms';
const C = 'https://tunel-c.devtunnels.ms';
function sessao(inicial) {
  const dados = new Map(inicial ? [[CHAVE_API_ATIVA, inicial]] : []);
  return { getItem: chave => dados.get(chave) ?? null, setItem: (chave, valor) => dados.set(chave, valor), removeItem: chave => dados.delete(chave) };
}
function pendente() {
  let resolver, rejeitar;
  const promessa = new Promise((sim, nao) => { resolver = sim; rejeitar = nao; });
  return { promessa, resolver, rejeitar };
}

test('normaliza espaços, barras, vazios e URLs repetidas; vazio usa a API local', () => {
  assert.deepEqual(listarUrlsApi(`  ${A}///, ,${B}/,${A}/  `), [A, B]);
  assert.deepEqual(listarUrlsApi(' , '), ['http://localhost:8080']);
  assert.equal(urlComApi(A + '/api'), A + '/api');
});

test('uma URL funciona diretamente sem nenhuma sondagem extra', async () => {
  let chamadas = 0;
  const resolvedor = criarResolvedorApi(` ${A}/ `, { buscar: () => { chamadas++; throw Error('Não deveria sondar'); }, armazenamento: sessao(B) });
  assert.equal(await resolvedor.resolver(), A);
  assert.equal(await resolvedor.resolver(), A);
  assert.equal(await resolvedor.redescobrir(A), A);
  assert.equal(chamadas, 0);
});

test('sonda todos em paralelo, ignora 502/404/503 e aceita 401 sem credenciais', async () => {
  const respostas = [pendente(), pendente(), pendente(), pendente()];
  const urls = [A, B, C, 'https://tunel-d.devtunnels.ms'];
  const chamadas = [];
  const armazenamento = sessao();
  const resolvedor = criarResolvedorApi(urls.join(','), { armazenamento, buscar: (url, opcoes) => {
    chamadas.push({ url, opcoes });
    return respostas[urls.indexOf(url.replace('/api/auth/me', ''))].promessa;
  } });
  const descoberta = resolvedor.resolver();
  const simultanea = resolvedor.resolver();
  assert.equal(descoberta, simultanea, 'As requisições devem compartilhar a descoberta pendente');
  assert.equal(chamadas.length, 4, 'Todas as sondagens começaram antes de qualquer resposta');
  respostas[0].resolver({ status: 502 });
  respostas[1].resolver({ status: 404 });
  respostas[2].resolver({ status: 503 });
  respostas[3].resolver({ status: 401 });
  assert.equal(await descoberta, urls[3]);
  assert.equal(armazenamento.getItem(CHAVE_API_ATIVA), urls[3]);
  assert.equal(await resolvedor.resolver(), urls[3]);
  assert.equal(chamadas.length, 4);
  for (const { url, opcoes } of chamadas) {
    assert.ok(url.endsWith('/api/auth/me'));
    assert.equal(opcoes.method, 'GET'); assert.equal(opcoes.credentials, 'omit');
    assert.equal(opcoes.headers?.Authorization, undefined);
    assert.ok(opcoes.signal.aborted, 'Libera as sondagens após a escolha');
  }
});

test('200 e 403 também confirmam disponibilidade, vencendo um túnel mais lento', async () => {
  for (const status of [200, 403]) {
    const lento = pendente();
    const resolvedor = criarResolvedorApi(`${A},${B}`, { armazenamento: sessao(),
      buscar: url => url.startsWith(A) ? lento.promessa : Promise.resolve({ status }) });
    assert.equal(await resolvedor.resolver(), B);
    lento.resolver({ status: 200 });
    assert.equal(await resolvedor.resolver(), B, 'Uma resposta atrasada não troca o vencedor');
  }
});

test('cache válido sobrevive à recriação e cache de uma lista antiga é descartado', async () => {
  const armazenamento = sessao(B);
  let chamadas = 0;
  const opcoes = { armazenamento, buscar: async () => { chamadas++; return { status: 200 }; } };
  assert.equal(await criarResolvedorApi(`${A},${B}`, opcoes).resolver(), B);
  assert.equal(chamadas, 0);
  armazenamento.setItem(CHAVE_API_ATIVA, 'https://antigo.invalid');
  const novo = criarResolvedorApi(`${A},${B}`, opcoes);
  assert.equal(armazenamento.getItem(CHAVE_API_ATIVA), null);
  assert.equal(await novo.resolver(), A);
  assert.equal(chamadas, 2);
});

test('falha posterior limpa o cache, redescobre B e ignora falhas atrasadas de A', async () => {
  const armazenamento = sessao(A);
  const chamadas = [];
  const resolvedor = criarResolvedorApi(`${A},${B}`, { armazenamento, buscar: async url => {
    assert.equal(armazenamento.getItem(CHAVE_API_ATIVA), null, 'Remove a URL anterior antes de sondar');
    chamadas.push(url);
    return { status: url.startsWith(A) ? 502 : 200 };
  } });
  assert.equal(await resolvedor.resolver(), A);
  const a = resolvedor.redescobrir(A);
  const b = resolvedor.redescobrir(A);
  assert.equal(await a, B); assert.equal(await b, B);
  assert.equal(armazenamento.getItem(CHAVE_API_ATIVA), B);
  assert.equal(chamadas.length, 2, 'Uma única rodada para falhas simultâneas');
  assert.equal(await resolvedor.redescobrir(A), B);
  assert.equal(chamadas.length, 2);
});

test('falha em todos usa a primeira URL sem cachear um servidor não confirmado', async () => {
  const armazenamento = sessao();
  const resolvedor = criarResolvedorApi(`${A},${B}`, { armazenamento,
    buscar: async url => { if (url.startsWith(A)) throw new TypeError('Rede indisponível'); return { status: 504 }; } });
  assert.equal(await resolvedor.resolver(), A);
  assert.equal(armazenamento.getItem(CHAVE_API_ATIVA), null);
});

test('timeout aborta os túneis e permite fallback mesmo quando o fetch não reage ao abort', async () => {
  const sinais = [];
  const resolvedor = criarResolvedorApi(`${A},${B}`, { armazenamento: sessao(), timeoutMs: 10,
    buscar: (_, { signal }) => { sinais.push(signal); return new Promise(() => {}); } });
  assert.equal(await resolvedor.resolver(), A);
  assert.equal(sinais.length, 2); assert.ok(sinais.every(s => s.aborted));
});

test('armazenamento bloqueado não quebra descoberta nem cache em memória', async () => {
  const armazenamento = { getItem() { throw Error('Bloqueado'); }, setItem() { throw Error('Bloqueado'); }, removeItem() { throw Error('Bloqueado'); } };
  let chamadas = 0;
  const resolvedor = criarResolvedorApi(`${A},${B}`, { armazenamento, buscar: async () => { chamadas++; return { status: 401 }; } });
  assert.equal(await resolvedor.resolver(), A);
  assert.equal(await resolvedor.resolver(), A);
  assert.equal(chamadas, 2);
});

test('somente rede e 502/503/504 invalidam disponibilidade, não autenticação ou cancelamento', () => {
  for (const status of [502, 503, 504]) assert.equal(falhaDeDisponibilidade({ response: { status } }), true);
  assert.equal(falhaDeDisponibilidade({ request: {} }), true);
  for (const status of [400, 401, 403, 404, 429, 500]) assert.equal(falhaDeDisponibilidade({ response: { status } }), false);
  assert.equal(falhaDeDisponibilidade({ request: {}, code: 'ERR_CANCELED' }), false);
  assert.equal(falhaDeDisponibilidade({ request: {}, config: { signal: { aborted: true } } }), false);
  assert.equal(falhaDeDisponibilidade(new Error('Erro de configuração')), false);
});

test('a troca permite repetir somente leituras uma vez, sem duplicar envios ou alterações', () => {
  for (const method of ['get', 'head', 'options']) assert.equal(podeRepetirConsulta({ method, baseURL: A }, B), true);
  for (const method of ['post', 'put', 'patch', 'delete']) assert.equal(podeRepetirConsulta({ method, baseURL: A }, B), false);
  assert.equal(podeRepetirConsulta({ method: 'get', baseURL: A }, A), false);
  assert.equal(podeRepetirConsulta({ method: 'get', baseURL: A, cobyteConsultaRepetida: true }, B), false);
  assert.equal(podeRepetirConsulta({ method: 'get', baseURL: A, signal: { aborted: true } }, B), false);
});
