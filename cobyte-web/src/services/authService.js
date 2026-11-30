import { desativarPush } from './webPushService';
import api, { obterToken, salvarToken, removerToken } from './api.js';

export function normalizarUsuario(usuario) {
  if (!usuario?.id || !usuario.nome || !['CLIENTE', 'SUPORTE', 'ADMIN', 'SUPER_ADMIN'].includes(usuario.perfil)) {
    throw new Error('A API retornou um formato de usuário inválido.');
  }
  if (usuario.perfil !== 'SUPER_ADMIN' && !usuario.empresaId) {
    throw new Error('A API não retornou o vínculo da empresa. Contate o administrador.');
  }
  return {
    ...usuario,
    id: String(usuario.id),
    // Compatibilidade com telas legadas de perfil, sidebar e chamados
    name: usuario.nome,
    role: ({ CLIENTE: 'client', SUPORTE: 'support', ADMIN: 'admin', SUPER_ADMIN: 'super_admin' })[usuario.perfil],
  };
}

export async function obterUsuarioDaSessao() {
  if (!obterToken()) return null;
  const { data: usuario } = await api.get('/api/usuarios/me');
  if (localStorage.getItem('cobyte-push-usuario') !== String(usuario.id)) {
    try { await desativarPush(); } catch { /* A inscrição é cancelada localmente mesmo sem acesso ao cadastro anterior. */ }
  }
  return normalizarUsuario(usuario);
}

export async function entrar(email, senha) {
  const payload = {
    email: String(email || '').trim(),
    senha,
  };

  const { data: dados } = await api.post('/api/auth/login', payload, { autenticada: false });

  if (typeof dados?.token !== 'string' || !dados.token) {
    throw new Error('A API não retornou um token de acesso válido.');
  }

  salvarToken(dados.token);
  const { data: perfil } = await api.get('/api/usuarios/me');
  if (localStorage.getItem('cobyte-push-usuario') !== String(perfil.id)) {
    try { await desativarPush(); } catch { /* Cancelamento local protege a troca de conta. */ }
  }
  const usuario = normalizarUsuario(perfil);
  return { ...usuario, token: dados.token };
}

export async function cadastrarUsuario({ nome, email, senha, cnpj, empresaInformada }) {
  const { data } = await api.post('/api/auth/cadastrar', {
    nome: String(nome || '').trim(), email: String(email || '').trim(), senha,
    cnpj: String(cnpj || '').trim(), empresaInformada: String(empresaInformada || '').trim(),
  }, { autenticada: false });
  if (!data?.id || data.perfil !== 'CLIENTE' || !data.empresaId) {
    throw new Error('A API não confirmou o cadastro. Verifique com a equipe antes de tentar novamente.');
  }
  return data;
}

export function sair() {
  removerToken();
}

export const login = entrar;
export const cadastrar = cadastrarUsuario;
export const logout = sair;
export const getUsuarioAtual = obterUsuarioDaSessao;
