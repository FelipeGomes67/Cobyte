import test from 'node:test';
import assert from 'node:assert/strict';
import { validarPaginaGestao, validarAvaliacao, validarDesempenho, validarAuditoria, formatarDadosAuditoria } from '../src/utils/dadosGestao.js';
import { rotaPermitidaPerfil } from '../src/utils/rotasAdmin.js';

test('somente ADMIN navega nas telas de qualidade e auditoria', () => {
  for (const rota of ['/admin/qualidade', '/admin/auditoria']) {
    assert.equal(rotaPermitidaPerfil('ADMIN', rota), true);
    for (const perfil of ['CLIENTE', 'SUPORTE', 'SUPER_ADMIN']) assert.equal(rotaPermitidaPerfil(perfil, rota), false);
  }
});

test('pagina recusa HTML do tunel, totais invalidos e avaliacoes adulteradas', () => {
  const item = { chamadoId: 'uuid', protocolo: 'COB-TESTE', titulo: 'Teste', solicitante: 'Cliente', nota: 5, comentario: '<script>não executar</script>', avaliadoEm: '2026-12-02T10:00:00', tecnicos: [{ id: 1, nome: 'Técnico' }] };
  const pagina = { content: [item], totalPages: 1, totalElements: 1, number: 0 };
  assert.equal(validarPaginaGestao(pagina, validarAvaliacao), pagina);
  for (const dados of ['<html>ngrok</html>', {}, { ...pagina, totalElements: -1 }, { ...pagina, content: [{ ...item, nota: 8 }] }, { ...pagina, content: [{ ...item, tecnicos: null }] }]) {
    assert.throws(() => validarPaginaGestao(dados, validarAvaliacao));
  }
});

test('tecnico sem avaliacoes preserva media ausente e recusa media fora do dominio', () => {
  const t = { tecnicoId: 1, nome: 'Ana', ativo: true, chamados: 0, concluidos: 0, ativos: 0, media: null, avaliacoes: 0, comSla: 0, noPrazo: 0 };
  assert.equal(validarDesempenho(t), true);
  assert.equal(validarDesempenho({ ...t, media: 6 }), false);
  assert.equal(validarDesempenho({ ...t, avaliacoes: undefined }), false);
});

test('auditoria exibe conteudo como texto e lida com valor nulo ou legado', () => {
  const valor = '{"instrucoesIa":"<img src=x onerror=alert(1)>"}';
  assert.equal(formatarDadosAuditoria(null), 'Sem valor');
  assert.equal(formatarDadosAuditoria('null'), 'Sem valor');
  assert.equal(formatarDadosAuditoria('valor legado'), 'valor legado');
  assert.ok(formatarDadosAuditoria(valor).includes('<img src=x onerror=alert(1)>'));
  assert.equal(validarAuditoria({ id: 1, autorNome: 'Sistema', autorPerfil: 'SISTEMA', acao: 'TESTE', entidade: 'SLA', referencia: 'ALTA', ocorridoEm: '2026-12-02', antes: null, depois: valor }), true);
});
