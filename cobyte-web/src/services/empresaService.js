import api from './api';
import { cnpjCompleto, normalizarCnpj } from '../utils/cnpj';
import { validarDadosAssistente } from '../utils/dadosAssistenteEmpresa';

export async function buscarEmpresaPorCnpj(cnpj, signal) {
  if (!cnpjCompleto(cnpj)) throw new Error('Informe o CNPJ completo, com 14 caracteres.');
  try {
    const { data } = await api.get('/api/empresas/por-cnpj', {
      params: { cnpj: normalizarCnpj(cnpj) }, autenticada: false, signal,
    });
    if (!data?.id || typeof data.nome !== 'string' || normalizarCnpj(data.cnpj) !== normalizarCnpj(cnpj)) {
      throw new Error('Resposta inválida ao consultar a empresa.');
    }
    return data;
  } catch (erro) {
    if (erro.status === 404) throw new Error('Nenhuma empresa ativa encontrada. Confira o CNPJ ou contate o administrador.', { cause: erro });
    throw erro;
  }
}
function politicaValida(p) {
  if (!p || !['CRITICA', 'ALTA', 'MEDIA', 'BAIXA', 'MELHORIA'].includes(p.prioridade) || typeof p.personalizada !== 'boolean') return false;
  if (p.prioridade === 'MELHORIA') return p.minutosPrimeiraResposta == null && p.minutosResolucao == null;
  return Number.isInteger(p.minutosPrimeiraResposta) && Number.isInteger(p.minutosResolucao)
    && p.minutosPrimeiraResposta >= 1 && p.minutosResolucao <= 525600 && p.minutosPrimeiraResposta <= p.minutosResolucao;
}
export async function obterConfiguracaoEmpresa(signal) {
  const [instrucoes, sla, assistente] = await Promise.all([
    api.get('/api/admin/empresa/instrucoes-ia', { signal }),
    api.get('/api/admin/empresa/politicas-sla', { signal }),
    api.get('/api/admin/empresa/assistente', { signal }),
  ]);
  if (!instrucoes.data?.empresaId || !(instrucoes.data.instrucoesIa == null || typeof instrucoes.data.instrucoesIa === 'string')
      || !Array.isArray(sla.data) || !sla.data.every(politicaValida)
      || !['CRITICA', 'ALTA', 'MEDIA', 'BAIXA', 'MELHORIA'].every(p => sla.data.some(item => item.prioridade === p))) {
    throw new Error('Resposta inválida ao carregar a configuração da empresa.');
  }
  return { instrucoes: instrucoes.data.instrucoesIa || '', politicas: sla.data, assistente: validarDadosAssistente(assistente.data) };
}

export async function salvarDadosAssistente(dados) {
  const { data } = await api.put('/api/admin/empresa/assistente', validarDadosAssistente(dados));
  return validarDadosAssistente(data);
}
export async function gerarInstrucoesEmpresa(descricaoNegocio, signal) {
  const descricao = String(descricaoNegocio || '').trim();
  if (descricao.length < 10 || descricao.length > 1000) {
    throw new Error('Descreva o negócio com 10 a 1000 caracteres.');
  }
  const { data } = await api.post('/api/admin/empresa/instrucoes-ia/gerar',
    { descricaoNegocio: descricao }, { signal, timeout: 90000 });
  if (typeof data?.instrucoesIaGeradas !== 'string' || !data.instrucoesIaGeradas.trim()
      || data.instrucoesIaGeradas.length > 4500) {
    throw new Error('A IA não retornou diretrizes válidas. Tente gerar novamente.');
  }
  return data.instrucoesIaGeradas.trim();
}

export async function salvarInstrucoesEmpresa(instrucoesIa) {
  const { data } = await api.put('/api/admin/empresa/instrucoes-ia', { instrucoesIa });
  if (!data?.empresaId || !(data.instrucoesIa == null || typeof data.instrucoesIa === 'string')) throw new Error('A API não confirmou as diretrizes.');
  return data;
}
export async function salvarPoliticaSla(prioridade, dados) {
  const { data } = await api.put('/api/admin/empresa/politicas-sla/' + prioridade, dados);
  if (!politicaValida(data) || data.prioridade !== prioridade) throw new Error('A API não confirmou a política de SLA.');
  return data;
}
export async function restaurarPoliticaSla(prioridade) {
  const { data } = await api.delete('/api/admin/empresa/politicas-sla/' + prioridade);
  if (!politicaValida(data) || data.prioridade !== prioridade) throw new Error('A API não confirmou a política padrão de SLA.');
  return data;
}
export async function listarEmpresasContratantes(page, signal) {
  const { data } = await api.get('/api/super-admin/empresas', { params: { page }, signal });
  if (!Array.isArray(data?.content) || !Number.isInteger(data.totalPages) || !Number.isInteger(data.totalElements)
      || !data.content.every(e => e?.id && typeof e.administradorDefinido === 'boolean')) {
    throw new Error('Resposta inválida ao carregar as empresas.');
  }
  return data;
}
export async function criarEmpresaContratante(dados) {
  const { data } = await api.post('/api/super-admin/empresas', dados);
  if (!data?.id) throw new Error('A API não confirmou o cadastro da empresa.');
  return data;
}
export async function criarAdministradorInicial(empresaId, dados) {
  const { data } = await api.post('/api/super-admin/empresas/' + encodeURIComponent(empresaId) + '/administrador-inicial', dados);
  return data;
}
