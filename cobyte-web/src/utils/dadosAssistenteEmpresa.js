import { LIMITES_CAMPOS_DIRETRIZES_IA } from './diretrizesIaTemplate.js';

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
