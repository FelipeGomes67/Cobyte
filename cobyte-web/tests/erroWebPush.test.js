import test from 'node:test';
import assert from 'node:assert/strict';
import { mensagemErroWebPush } from '../src/utils/erroWebPush.js';

test('traduz o AbortError do Firefox com orientações e preserva os avisos no site', () => {
  const texto = mensagemErroWebPush({ name: 'AbortError', message: 'Error retrieving push subscription.' });
  assert.match(texto, /ativar as notificações/);
  assert.match(texto, /permissão/);
  assert.match(texto, /outra rede ou navegador/);
  assert.match(texto, /sino do site continuam disponíveis/);
  assert.doesNotMatch(texto, /Error retrieving|Firefox não suporta/);
});

test('distingue consulta inicial, ativação e desativação sem exibir erro técnico', () => {
  const erro = new Error('Internal push service error');
  assert.match(mensagemErroWebPush(erro, { acao: 'consultar' }), /verificar as notificações/);
  assert.match(mensagemErroWebPush(erro, { acao: 'desativar' }), /confirmar a desativação/);
  assert.doesNotMatch(mensagemErroWebPush(erro), /Internal push/);
});

test('permissão negada explica como autorizar em vez de culpar a conexão', () => {
  for (const opcoes of [{ name: 'NotAllowedError' }, { name: 'AbortError' }]) {
    assert.match(mensagemErroWebPush(opcoes, { permissao: 'denied' }), /Abra as permissões do site/);
  }
});

test('falha de rede, incompatibilidade e configuração têm orientações próprias', () => {
  assert.match(mensagemErroWebPush({ code: 'ERR_NETWORK' }), /Confira sua conexão/);
  assert.match(mensagemErroWebPush({ response: { status: 503 }, message: 'Internal Server Error' }), /tente novamente em instantes/);
  assert.match(mensagemErroWebPush({ name: 'NotSupportedError' }), /conexão segura/);
  assert.match(mensagemErroWebPush({ name: 'InvalidAccessError' }), /avise o suporte/);
  assert.match(mensagemErroWebPush(new Error('As chaves Web Push ainda não foram configuradas no servidor.')), /verificar a configuração/);
});

test('erro ausente ou desconhecido nunca mostra detalhes internos ao usuário', () => {
  assert.match(mensagemErroWebPush(undefined), /Não foi possível ativar/);
  assert.doesNotMatch(mensagemErroWebPush({ response: { data: { message: 'Secret debug text' } } }), /Secret debug/);
});
