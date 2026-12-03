import test from 'node:test';
import assert from 'node:assert/strict';
import { destinoAposLogin, rotaInicial, rotaPermitidaPerfil } from '../src/utils/rotasAdmin.js';
import { normalizarCnpj, cnpjCompleto } from '../src/utils/cnpj.js';

test('super admin acessa somente empresas contratantes e a propria conta', () => {
  for (const caminho of ['/super-admin/empresas', '/perfil', '/configuracoes?aba=seguranca']) {
    assert.equal(rotaPermitidaPerfil('SUPER_ADMIN', caminho), true);
  }
  for (const caminho of ['/admin/usuarios', '/admin/empresa', '/dashboard', '/chamados/123', '/notificacoes', '/usuarios-pendentes']) {
    assert.equal(rotaPermitidaPerfil('SUPER_ADMIN', caminho), false);
    assert.equal(destinoAposLogin('SUPER_ADMIN', caminho), '/super-admin/empresas');
  }
});
test('admin da empresa preserva rotas locais sem abrir painel global', () => {
  for (const caminho of ['/admin/usuarios', '/admin/empresa', '/admin/chamados', '/usuarios-pendentes']) {
    assert.equal(rotaPermitidaPerfil('ADMIN', caminho), true);
  }
  for (const caminho of ['/super-admin/empresas', '/dashboard', '/chamados/novo', '/relatorios']) {
    assert.equal(rotaPermitidaPerfil('ADMIN', caminho), false);
  }
  for (const perfil of ['SUPORTE', 'CLIENTE']) {
    assert.equal(rotaPermitidaPerfil(perfil, '/admin/empresa'), false);
    assert.equal(rotaPermitidaPerfil(perfil, '/super-admin/empresas'), false);
    assert.equal(rotaPermitidaPerfil(perfil, '/chamados/id-publico'), true);
  }
  assert.equal(rotaPermitidaPerfil('DESCONHECIDO', '/dashboard'), false);
});
test('redirecionamento de login respeita o perfil e recusa destinos externos', () => {
  assert.equal(rotaInicial('ADMIN'), '/admin/dashboard');
  assert.equal(rotaInicial('SUPER_ADMIN'), '/super-admin/empresas');
  assert.equal(rotaInicial('SUPORTE'), '/dashboard');
  assert.equal(destinoAposLogin('SUPORTE', '/chamados/abc?origem=lista'), '/chamados/abc?origem=lista');
  for (const destino of ['https://site.externo', '//site.externo', '/\\\\site.externo', null]) {
    assert.equal(destinoAposLogin('CLIENTE', destino), '/dashboard');
  }
});
test('consulta exige CNPJ completo e normaliza apenas a formatacao aceita pela API', () => {
  assert.equal(normalizarCnpj('12.345.678/0001-90'), '12345678000190');
  assert.equal(normalizarCnpj(' ab.cde.fgh/ijkl-12 '), 'ABCDEFGHIJKL12');
  assert.equal(cnpjCompleto('12.345.678/0001-90'), true);
  assert.equal(cnpjCompleto('ab.cde.fgh/ijkl-12'), true);
  for (const cnpj of ['', '1234', '1234567890123', 'ABCDEFGHIJKLMN', '123456789012345', '12!345678000190']) {
    assert.equal(cnpjCompleto(cnpj), false);
  }
});

test('admin recusa detalhes sem UUID e rotas operacionais fora da consulta administrativa', () => {
  for (const caminho of ['/chamados/id-publico', '/chamado/id-publico', '/dashboard/id-publico',
    '/todos-chamados/id-publico', '/meus-chamados/id-publico', '/historico/id-publico',
    '/chamados-empresa/id-publico']) {
    assert.equal(rotaPermitidaPerfil('ADMIN', caminho), false, caminho);
    assert.equal(destinoAposLogin('ADMIN', caminho), '/admin/dashboard');
  }
  assert.equal(rotaPermitidaPerfil('ADMIN', '/admin/chamados'), true);
});
