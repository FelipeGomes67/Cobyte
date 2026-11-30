const rotasAdmin = new Set([
  '/admin/usuarios', '/admin/empresas', '/admin/empresa', '/admin/chamados',
  '/usuarios-pendentes', '/perfil', '/configuracoes',
]);
const rotasSuperAdmin = new Set(['/super-admin/empresas', '/perfil', '/configuracoes']);

export function rotaInicial(perfil) {
  return perfil === 'SUPER_ADMIN' ? '/super-admin/empresas' : perfil === 'ADMIN' ? '/admin/usuarios' : '/dashboard';
}

export function rotaPermitidaAdmin(caminho) {
  const rota = caminho.replace(/\/$/, '');
  if (rotasAdmin.has(rota)) return true;
  return /^\/(chamado|chamados)\/[^/]+$/.test(rota) && rota !== '/chamados/novo';
}

export function rotaPermitidaPerfil(perfil, caminho) {
  const rota = caminho.split(/[?#]/)[0].replace(/\/$/, '') || '/';
  if (perfil === 'SUPER_ADMIN') return rotasSuperAdmin.has(rota);
  if (perfil === 'ADMIN') return rotaPermitidaAdmin(rota);
  return ['CLIENTE', 'SUPORTE'].includes(perfil) && !/^\/(admin|super-admin)(?:\/|$)/.test(rota);
}

export function destinoAposLogin(perfil, destino) {
  return typeof destino === 'string' && destino.startsWith('/') && !destino.startsWith('//')
    && !destino.includes('\\') && rotaPermitidaPerfil(perfil, destino) ? destino : rotaInicial(perfil);
}
