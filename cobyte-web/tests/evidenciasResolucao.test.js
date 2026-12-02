import test from 'node:test';
import assert from 'node:assert/strict';
import { adicionarEvidencias, validarResolucao, validarPaginaResolucoes, LIMITE_EVIDENCIAS } from '../src/utils/evidenciasResolucao.js';
import { rotaPermitidaPerfil, destinoAposLogin } from '../src/utils/rotasAdmin.js';

test('resolver exige descrição e novos arquivos com formato e tamanho válidos', () => {
  const arquivo = { name: 'comprovacao.png', size: 200 };
  assert.equal(validarResolucao('  Acesso corrigido e verificado.  ', [arquivo]), 'Acesso corrigido e verificado.');
  for (const [texto, arquivos] of [['', [arquivo]], ['curto', [arquivo]], ['x'.repeat(4001), [arquivo]], ['Solução aplicada', []],
    ['Solução aplicada', [{ name: 'foto.png.exe', size: 100 }]], ['Solução aplicada', [{ name: 'foto.png', size: 0 }]],
    ['Solução aplicada', [{ name: 'foto.png', size: LIMITE_EVIDENCIAS + 1 }]], ['Solução aplicada', Array(11).fill(arquivo)]]) {
    assert.throws(() => validarResolucao(texto, arquivos));
  }
});

test('seletor compartilhado soma evidências e áudio sem perder anexos anteriores', () => {
  const antigo = { name: 'antes.pdf', size: 100 };
  const novo = { name: 'depois.jpg', size: 100 };
  const entrada = [antigo];
  assert.deepEqual(adicionarEvidencias(entrada, [novo], 500), [antigo, novo]);
  assert.deepEqual(entrada, [antigo]);
  assert.throws(() => adicionarEvidencias(entrada, [novo], LIMITE_EVIDENCIAS));
  assert.throws(() => adicionarEvidencias(entrada, [{ name: 'instrucoes.html', size: 100 }]));
});

test('resposta HTML ou evidência sem anexos em formato válido não quebra a tela', () => {
  for (const corpo of ['<html>ngrok</html>', {}, { content: [{ id: 1 }], totalElements: 1, totalPages: 1 }]) {
    assert.throws(() => validarPaginaResolucoes(corpo));
  }
  const pagina = { content: [{ id: 1, descricao: '<script>texto apenas</script>', tecnicoNome: 'Ana', registradoEm: '2026-12-02', anexos: [{ id: 1, nomeArquivo: 'comprovacao.png' }] }], totalElements: 1, totalPages: 1 };
  assert.equal(validarPaginaResolucoes(pagina), pagina);
});

test('admin abre somente detalhes com UUID e super admin permanece sem acesso', () => {
  const id = 'fedecf77-656c-41f6-beba-916055c41f08';
  for (const caminho of ['/admin/chamados/' + id, '/chamados/' + id]) {
    assert.equal(rotaPermitidaPerfil('ADMIN', caminho), true);
    assert.equal(destinoAposLogin('ADMIN', caminho), caminho);
    assert.equal(rotaPermitidaPerfil('SUPER_ADMIN', caminho), false);
  }
  for (const caminho of ['/admin/chamados/novo', '/admin/chamados/123', '/admin/chamados/../../usuarios', '/chamados/novo']) {
    assert.equal(rotaPermitidaPerfil('ADMIN', caminho), false);
  }
});
