export const LIMITE_DIRETRIZES_IA = 6000;
export const LIMITES_CAMPOS_DIRETRIZES_IA = Object.freeze({
  ramo: 120,
  regimeOperacao: 160,
  sistemasCriticos: 600,
  sistemasInternos: 500,
  informacoesAdicionais: 1800,
});

function limparCampo(valor, nome, limite, multilinha = false) {
  if (valor == null) return '';
  if (typeof valor !== 'string') throw new TypeError('O campo ' + nome + ' deve ser um texto.');
  const normalizado = valor.normalize('NFC').replace(/\r\n?/g, '\n')
    .replace(/\p{Cc}/gu, caractere => caractere === '\n' || caractere === '\t' ? caractere : '');
  const texto = multilinha
    ? normalizado.split('\n').map(linha => linha.replace(/[ \t]+/g, ' ').trim()).join('\n').replace(/\n{3,}/g, '\n\n').trim()
    : normalizado.replace(/\s+/g, ' ').trim();
  if (texto.length > limite) throw new RangeError('O campo ' + nome + ' deve ter no máximo ' + limite + ' caracteres.');
  return texto;
}

/** Gera um rascunho local; não consulta IA, não altera o objeto recebido e não salva configurações. */
export function gerarTextoDiretrizesIa({
  ramo, regimeOperacao, sistemasCriticos, sistemasInternos, informacoesAdicionais,
} = {}) {
  const setor = limparCampo(ramo, 'ramo de atuação', LIMITES_CAMPOS_DIRETRIZES_IA.ramo);
  const regime = limparCampo(regimeOperacao, 'regime de funcionamento', LIMITES_CAMPOS_DIRETRIZES_IA.regimeOperacao);
  const essenciais = limparCampo(sistemasCriticos, 'processos e sistemas essenciais', LIMITES_CAMPOS_DIRETRIZES_IA.sistemasCriticos);
  const internos = limparCampo(sistemasInternos, 'sistemas administrativos / internos', LIMITES_CAMPOS_DIRETRIZES_IA.sistemasInternos);
  const adicionais = limparCampo(informacoesAdicionais, 'informações adicionais', LIMITES_CAMPOS_DIRETRIZES_IA.informacoesAdicionais, true);
  if (!setor || !essenciais) throw new Error('Informe o ramo de atuação e os processos e sistemas essenciais.');

  const blocos = [
    'Segmento: ' + setor + '. Regime de funcionamento: ' + (regime || 'não informado') + '.',
    ...(adicionais ? ['Particularidades da Operação:\n' + adicionais] : []),
    'Regra de Calibragem de Prioridade (siga estritamente os critérios abaixo sem rebaixar o nível):',
    'CRITICA (Nível máximo — não rebaixe para ALTA): Falhas totais, indisponibilidade em processos essenciais/core do negócio, queda de rede da unidade ou incidentes de segurança. Processos e sistemas essenciais desta empresa: ' + essenciais + '. Exemplo: queda da rede da unidade impede a operação dos sistemas essenciais.',
    'ALTA (Bloqueio operacional — não rebaixe para MEDIA): Falhas que impedem o atendimento ou a operação principal de um setor/posto sem alternativa rápida. Considere os bloqueios em: ' + essenciais + '. Exemplo: um posto de atendimento não consegue concluir sua operação principal e não dispõe de alternativa rápida.',
    'MEDIA (Impacto parcial ou interno): Lentidão sem queda total, sistemas administrativos internos ou problemas com equipamento alternativo disponível. Sistemas administrativos / internos: ' + (internos || 'não informados') + '. Exemplo: falha em uma ferramenta interna tem alternativa disponível e não bloqueia o atendimento.',
    'BAIXA (Sem impacto operacional): Periféricos secundários, dúvidas operacionais ou ajustes simples sem bloqueio. Exemplo: orientação para ajustar a visualização de um relatório, com a operação preservada.',
    'MELHORIA: Sugestões de novos recursos ou melhorias sem falha ativa. Exemplo: solicitação de um novo filtro ou relatório para facilitar uma atividade que já funciona.',
  ];
  const texto = blocos.join('\n\n');
  if (texto.length > LIMITE_DIRETRIZES_IA) {
    throw new RangeError('As diretrizes excedem 6000 caracteres. Reduza os campos antes de gerar novamente.');
  }
  return texto;
}
