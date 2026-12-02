import test from 'node:test';
import assert from 'node:assert/strict';
import {
  gerarTextoDiretrizesIa, LIMITE_DIRETRIZES_IA, LIMITES_CAMPOS_DIRETRIZES_IA,
} from '../src/utils/diretrizesIaTemplate.js';

const campos = {
  ramo: 'Varejo / E-commerce',
  regimeOperacao: 'Operação contínua 24/7',
  sistemasCriticos: 'Caixa, pagamento e catálogo de produtos',
  sistemasInternos: 'Controle de férias e intranet',
  informacoesAdicionais: '',
};

test('preserva calibragem e ordem dos cinco níveis sem rebaixamento', () => {
  const texto = gerarTextoDiretrizesIa(campos);
  assert.ok(texto.startsWith('Segmento: Varejo / E-commerce.'));
  assert.ok(texto.includes('Regime de funcionamento: Operação contínua 24/7.'));
  assert.ok(texto.includes('Regra de Calibragem de Prioridade (siga estritamente os critérios abaixo sem rebaixar o nível):'));
  const titulos = [
    'CRITICA (Nível máximo — não rebaixe para ALTA):',
    'ALTA (Bloqueio operacional — não rebaixe para MEDIA):',
    'MEDIA (Impacto parcial ou interno):',
    'BAIXA (Sem impacto operacional):',
    'MELHORIA:',
  ];
  const posicoes = titulos.map(titulo => texto.indexOf(titulo));
  assert.ok(posicoes.every(posicao => posicao >= 0));
  assert.deepEqual([...posicoes].sort((a, b) => a - b), posicoes);
  assert.ok(texto.includes('incidentes de segurança'));
  assert.ok(!texto.includes('```'));
  assert.ok(!/^#/m.test(texto));
});

test('essenciais calibram CRITICA e ALTA enquanto sistemas internos ficam em MEDIA', () => {
  const texto = gerarTextoDiretrizesIa(campos);
  const critica = texto.slice(texto.indexOf('CRITICA ('), texto.indexOf('ALTA ('));
  const alta = texto.slice(texto.indexOf('ALTA ('), texto.indexOf('MEDIA ('));
  const media = texto.slice(texto.indexOf('MEDIA ('), texto.indexOf('BAIXA ('));
  for (const trecho of [critica, alta]) {
    assert.ok(trecho.includes(campos.sistemasCriticos));
    assert.ok(!trecho.includes(campos.sistemasInternos));
  }
  assert.ok(media.includes(campos.sistemasInternos));
});

test('inclui particularidades opcionais sem perder parágrafos e sem inventar horários', () => {
  const texto = gerarTextoDiretrizesIa({
    ...campos, ramo: 'Cooperativa de serviços', regimeOperacao: '',
    informacoesAdicionais: '  Fechamento mensal no último dia útil.\r\n\r\n Equipe reduzida aos domingos.  ',
  });
  assert.ok(texto.includes('Segmento: Cooperativa de serviços.'));
  assert.ok(texto.includes('Regime de funcionamento: não informado.'));
  assert.ok(texto.includes('Particularidades da Operação:\nFechamento mensal no último dia útil.\n\nEquipe reduzida aos domingos.'));
  assert.ok(!gerarTextoDiretrizesIa(campos).includes('Particularidades da Operação:'));
  assert.ok(!gerarTextoDiretrizesIa({ ...campos, informacoesAdicionais: '   ' }).includes('Particularidades da Operação:'));
});

test('exige ramo e sistemas essenciais e aceita campos opcionais ausentes', () => {
  for (const entrada of [undefined, {}, { ramo: 'Loja' }, { sistemasCriticos: 'Caixa' },
    { ...campos, ramo: '   ' }, { ...campos, sistemasCriticos: '\n  ' }]) {
    assert.throws(() => gerarTextoDiretrizesIa(entrada), /Informe o ramo/);
  }
  const texto = gerarTextoDiretrizesIa({ ramo: 'Loja', sistemasCriticos: 'Caixa' });
  assert.ok(texto.includes('Sistemas administrativos / internos: não informados.'));
  assert.ok(texto.length <= LIMITE_DIRETRIZES_IA);
});

test('suporta todos os campos no tamanho máximo mantendo as regras dentro de 6000 caracteres', () => {
  const entrada = Object.fromEntries(Object.entries(LIMITES_CAMPOS_DIRETRIZES_IA).map(([campo, limite]) => [campo, 'x'.repeat(limite)]));
  const texto = gerarTextoDiretrizesIa(entrada);
  assert.ok(texto.length <= 6000, 'Tamanho gerado: ' + texto.length);
  assert.ok(texto.includes('CRITICA (Nível máximo — não rebaixe para ALTA):'));
  assert.ok(texto.includes('ALTA (Bloqueio operacional — não rebaixe para MEDIA):'));
  assert.ok(texto.includes('MELHORIA:'));
  assert.ok(texto.includes('Particularidades da Operação:'));
});

test('recusa campos excessivos em vez de cortar silenciosamente conteúdo ou regras', () => {
  for (const [campo, limite] of Object.entries(LIMITES_CAMPOS_DIRETRIZES_IA)) {
    assert.throws(() => gerarTextoDiretrizesIa({ ...campos, [campo]: 'x'.repeat(limite + 1) }), RangeError);
  }
  assert.throws(() => gerarTextoDiretrizesIa({ ...campos, informacoesAdicionais: 'x'.repeat(6000) }), RangeError);
});

test('normaliza os campos e gera sempre o mesmo rascunho sem modificar a entrada', () => {
  const entrada = Object.freeze({
    ...campos, ramo: '  Saúde / Hospitalar  ', sistemasCriticos: '  Atendimento\n  e   prontuário ',
  });
  const texto = gerarTextoDiretrizesIa(entrada);
  assert.ok(texto.includes('Segmento: Saúde / Hospitalar.'));
  assert.ok(texto.includes('Atendimento e prontuário'));
  assert.equal(gerarTextoDiretrizesIa(entrada), texto);
  assert.equal(entrada.sistemasCriticos, '  Atendimento\n  e   prontuário ');
});
