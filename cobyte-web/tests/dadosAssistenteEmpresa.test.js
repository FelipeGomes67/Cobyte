import test from 'node:test';
import assert from 'node:assert/strict';
import { ASSISTENTE_VAZIO, validarDadosAssistente } from '../src/utils/dadosAssistenteEmpresa.js';
import { gerarTextoDiretrizesIa } from '../src/utils/diretrizesIaTemplate.js';

test('preserva rascunho parcial e os campos de Outro sem exigir gerar diretrizes', () => {
  const rascunho = { ...ASSISTENTE_VAZIO, ramo: 'Outro', ramoOutro: 'Operação portuária', informacoesAdicionais: 'Turnos\n24 horas' };
  const restaurado = validarDadosAssistente(JSON.parse(JSON.stringify(rascunho)));
  assert.deepEqual(restaurado, rascunho);
  assert.notEqual(restaurado, rascunho);
  assert.throws(() => gerarTextoDiretrizesIa(restaurado), /essenciais/);
});

test('campos restaurados geram novo rascunho sem perder detalhes ou mudar os dados salvos', () => {
  const salvos = { ...ASSISTENTE_VAZIO, ramo: 'Saúde / Hospitalar', regimeOperacao: 'Operação contínua 24/7', sistemasCriticos: 'Prontuário e atendimento', sistemasInternos: 'Férias', informacoesAdicionais: 'Unidade de emergência 24 horas' };
  const restaurados = validarDadosAssistente(salvos);
  const texto = gerarTextoDiretrizesIa(restaurados);
  assert.ok(texto.includes('Prontuário e atendimento'));
  assert.ok(texto.includes('Unidade de emergência 24 horas'));
  assert.deepEqual(restaurados, salvos);
});

test('recusa respostas incompletas, HTML, tipos incorretos e dados que seriam truncados', () => {
  for (const dados of [null, [], '<html>túnel</html>', {}, { ...ASSISTENTE_VAZIO, ramo: 123 },
    { ...ASSISTENTE_VAZIO, sistemasCriticos: 'a'.repeat(601) }, { ...ASSISTENTE_VAZIO, ramoOutro: 'a'.repeat(121) }]) {
    assert.throws(() => validarDadosAssistente(dados), /inválidos/);
  }
  const comEmpresaForjada = { ...ASSISTENTE_VAZIO, empresaId: 999 };
  assert.deepEqual(validarDadosAssistente(comEmpresaForjada), ASSISTENTE_VAZIO);
});
