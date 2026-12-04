const TIPOS = new Set(['TRIAGEM_CONCLUIDA', 'TRIAGEM_REVISAO', 'TRIAGEM_CANCELADA', 'TRIAGEM_FALHOU']);
const identificador = valor => /^(0|[1-9]\d*)$/.test(String(valor ?? '')) ? String(valor) : null;

// O primeiro carregamento define a base e não anuncia o histórico antigo.
// IDs já vistos são preservados por sessão; respostas repetidas não geram novos toasts.
export function observarTriagens(estado, itens) {
  const validos = (Array.isArray(itens) ? itens : []).filter(n => identificador(n?.id));
  if (!estado || !identificador(estado.base) || !Array.isArray(estado.vistos)) {
    const base = validos.reduce((maior, n) => BigInt(n.id) > BigInt(maior) ? String(n.id) : maior, '0');
    return { estado: { base, vistos: [] }, novas: [] };
  }
  const vistos = new Set(estado.vistos.map(identificador).filter(Boolean));
  const novas = [];
  for (const n of [...validos].sort((a,b) => BigInt(a.id) > BigInt(b.id) ? 1 : -1)) {
    const id = String(n.id);
    if (BigInt(id) <= BigInt(estado.base) || vistos.has(id)) continue;
    vistos.add(id);
    if (TIPOS.has(n.tipo) && !n.lida && typeof n.titulo === 'string' && typeof n.mensagem === 'string') novas.push(n);
  }
  return { estado: { base: estado.base, vistos: [...vistos].slice(-200) }, novas };
}

export function avisoDasTriagens(novas) {
  if (!novas.length) return null;
  if (novas.length > 1) return {
    tipo: novas.every(n => n.tipo === 'TRIAGEM_CONCLUIDA') ? 'sucesso' : 'aviso',
    titulo: 'Triagem de ' + novas.length + ' chamados atualizada',
    mensagem: 'As análises automáticas terminaram. Confira os resultados nas notificações.',
    destino: '/notificacoes', textoAcao: 'Ver notificações',
  };
  const n = novas[0];
  const id = String(n.chamadoId || '');
  return { tipo: n.tipo === 'TRIAGEM_CONCLUIDA' ? 'sucesso' : 'aviso',
    titulo: n.titulo, mensagem: n.mensagem.length > 220 ? n.mensagem.slice(0, 217).trimEnd() + '...' : n.mensagem,
    destino: /^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(id) ? '/chamados/' + id : '/notificacoes',
    textoAcao: 'Ver chamado',
  };
}
