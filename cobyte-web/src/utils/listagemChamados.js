const ENCERRADOS = new Set(['Resolvido', 'Fechado', 'Cancelado']);

// A consulta da API já limita os dados à empresa autenticada.
// Somente a visão pessoal restringe novamente pelo solicitante/técnico.
export function filtrarChamadosPorVisao(chamados, usuario, visao) {
  const suporte = usuario?.perfil === 'SUPORTE' || usuario?.perfil === 'ADMIN' || usuario?.role === 'support';
  const pessoal = visao === 'mine' || (visao !== 'history' && !suporte);
  return chamados.filter(chamado => {
    if (ENCERRADOS.has(chamado.status) !== (visao === 'history')) return false;
    if (!pessoal) return true;
    if (usuario?.id == null) return false;
    const participa = suporte && chamado.tecnicos?.some(tecnico => String(tecnico.id) === String(usuario.id));
    const responsavel = suporte ? chamado.responsavelId : chamado.solicitanteId;
    return participa || (responsavel != null && String(responsavel) === String(usuario.id));
  });
}

export function chamadosEmAndamento(chamados) {
  return chamados.filter(chamado => !ENCERRADOS.has(chamado.status));
}
