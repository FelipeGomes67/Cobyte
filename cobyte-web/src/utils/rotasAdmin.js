const rotasAdmin = new Set([
  '/admin/dashboard', '/admin/usuarios', '/admin/empresas', '/admin/empresa', '/admin/chamados',
  '/admin/qualidade', '/admin/auditoria',
  '/usuarios-pendentes', '/perfil', '/configuracoes',
]);
const rotasSuperAdmin = new Set(['/super-admin/empresas', '/perfil', '/configuracoes']);

export function rotaInicial(perfil) {
  return perfil === 'SUPER_ADMIN' ? '/super-admin/empresas' : perfil === 'ADMIN' ? '/admin/dashboard' : '/dashboard';
}

export function rotaPermitidaAdmin(caminho) {
  const rota = caminho.replace(/\/$/, '');
  return rotasAdmin.has(rota) || /^\/(?:admin\/chamados|chamados)\/[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(rota);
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
