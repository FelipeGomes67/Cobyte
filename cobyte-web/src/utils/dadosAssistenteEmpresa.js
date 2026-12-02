import { gerarTextoDiretrizesIa, LIMITES_CAMPOS_DIRETRIZES_IA } from './diretrizesIaTemplate.js';

export const ASSISTENTE_VAZIO = Object.freeze({
  ramo: '', ramoOutro: '', regimeOperacao: '', sistemasCriticos: '', sistemasInternos: '', informacoesAdicionais: '',
});

// Compartilhado pelo carregamento e pelo envio; não descarta campos de rascunhos parciais.
export function validarDadosAssistente(dados) {
  if (!dados || typeof dados !== 'object' || Array.isArray(dados)) throw new Error('Dados do assistente inválidos.');
  return Object.fromEntries(Object.keys(ASSISTENTE_VAZIO).map(campo => {
    const valor = dados[campo];
    const limite = campo === 'ramoOutro' ? LIMITES_CAMPOS_DIRETRIZES_IA.ramo : LIMITES_CAMPOS_DIRETRIZES_IA[campo];
    if (typeof valor !== 'string' || valor.length > limite) throw new Error('Dados do assistente inválidos ou acima do limite permitido.');
    return [campo, valor];
  }));
}

export async function salvarAssistenteEGerarDiretrizes(dados, salvar) {
  const campos = validarDadosAssistente(dados);
  const texto = gerarTextoDiretrizesIa({
    ...campos,
    ramo: campos.ramo === 'Outro' ? campos.ramoOutro : campos.ramo,
  });
  // Só disponibiliza o rascunho quando a persistência dos campos for confirmada.
  const salvos = validarDadosAssistente(await salvar(campos));
  return { salvos, texto };
}
