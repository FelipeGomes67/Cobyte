import api from './api';

function pagina(dados) {
  if (!Array.isArray(dados?.content) || !Number.isInteger(dados.totalPages) || !Number.isInteger(dados.totalElements)) {
    throw new Error('Resposta inválida ao carregar usuários.');
  }
  return dados;
}
export async function listarUsuariosPendentes() {
  const { data } = await api.get('/api/usuarios/pendentes');
  if (!Array.isArray(data)) throw new Error('Resposta inválida ao carregar usuários pendentes.');
  return data;
}
export async function aprovarUsuario(id) {
  const { data } = await api.patch('/api/usuarios/' + encodeURIComponent(id) + '/aprovar', {});
  if (String(data?.id) !== String(id) || data?.aprovado !== true) throw new Error('A API não confirmou a aprovação. Atualize a lista antes de tentar novamente.');
  return data;
}
export async function listarUsuariosEmpresa({ page = 0, busca = '', perfil = '' }, signal) {
  const { data } = await api.get('/api/admin/usuarios', { params: { page, busca, perfil: perfil || undefined }, signal });
  return pagina(data);
}
export async function criarUsuarioEmpresa(dados) {
  const { data } = await api.post('/api/admin/usuarios', dados);
  return data;
}
export async function editarUsuarioEmpresa(id, perfil, empresaId) {
  const { data } = await api.patch('/api/admin/usuarios/' + encodeURIComponent(id), { perfil, empresaId });
  return data;
}
export async function alterarAcessoUsuario(id, ativo) {
  const { data } = await api.patch('/api/admin/usuarios/' + encodeURIComponent(id) + '/acesso', { ativo });
  return data;
}
