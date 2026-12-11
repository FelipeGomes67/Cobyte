import test from 'node:test';
import assert from 'node:assert/strict';
import { temFiltrosChamados } from '../src/utils/filtrosLista.js';

test('lista sem busca ou filtros usa o estado vazio da tela, não o de pesquisa', () => {
  assert.equal(temFiltrosChamados(undefined), false);
  assert.equal(temFiltrosChamados('   ', { status: '', inicio: '', pagina: '2' }), false);
  assert.equal(temFiltrosChamados('', { status: null, origem: false }), false);
});

test('busca e cada filtro efetivo distinguem ausência de resultados de lista vazia', () => {
  assert.equal(temFiltrosChamados('COB-123'), true);
  for (const campo of ['status', 'prioridade', 'origem', 'responsavel', 'empresa', 'inicio', 'fim', 'sla', 'mensagem']) {
    assert.equal(temFiltrosChamados('', { [campo]: 'valor' }), true, campo);
  }
});

test('filtros ocultos de URLs antigas não sugerem limpar critérios que não são aplicados', () => {
  const filtros = { responsavel: 'id:15', empresa: 'Outra' };
  assert.equal(temFiltrosChamados('', filtros, { ocultarEmpresa: true, ocultarFiltroResponsavel: true }), false);
  assert.equal(temFiltrosChamados('', filtros, { ocultarEmpresa: true }), true);
  assert.equal(temFiltrosChamados('', { ...filtros, sla: 'vencido' }, { ocultarEmpresa: true, ocultarFiltroResponsavel: true }), true);
});
