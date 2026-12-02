export const SEM_RESPONSAVEL = 'sem-responsavel';

function nomeValido(valor) {
  if (typeof valor !== 'string') return '';
  const nome = valor.trim();
  return ['', '—', 'Não atribuído'].includes(nome) ? '' : nome;
}

export function tecnicosDoChamado(chamado) {
  const equipe = new Map();
  const adicionar = (id, nome) => {
    nome = nomeValido(nome);
    const possuiId = id != null && String(id).trim() !== '';
    if (!possuiId && !nome) return;
    if (!possuiId && [...equipe.values()].some(t => t.nome === nome)) return;
    const valor = possuiId ? 'id:' + id : 'nome:' + nome;
    if (!equipe.has(valor)) equipe.set(valor, { valor, nome: nome || 'Técnico ' + id });
  };
  for (const tecnico of Array.isArray(chamado.tecnicos) ? chamado.tecnicos : []) {
    if (tecnico && typeof tecnico === 'object') adicionar(tecnico.id, tecnico.nome);
  }
  const responsavel = chamado.responsavel;
  adicionar(chamado.responsavelId ?? responsavel?.id,
    typeof responsavel === 'string' ? responsavel : responsavel?.nome || chamado.assigneeName);
  return [...equipe.values()];
}

export function opcoesTecnicos(chamados) {
  const opcoes = new Map();
  let semResponsavel = false;
  for (const chamado of chamados) {
    const equipe = tecnicosDoChamado(chamado);
    if (!equipe.length) semResponsavel = true;
    for (const tecnico of equipe) if (!opcoes.has(tecnico.valor)) opcoes.set(tecnico.valor, tecnico);
  }
  const tecnicos = [...opcoes.values()].sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR') || a.valor.localeCompare(b.valor));
  const nomes = new Map();
  for (const tecnico of tecnicos) nomes.set(tecnico.nome, (nomes.get(tecnico.nome) || 0) + 1);
  return [
    ...tecnicos.map(t => ({ ...t, nome: nomes.get(t.nome) > 1 && t.valor.startsWith('id:') ? `${t.nome} (#${t.valor.slice(3)})` : t.nome })),
    ...(semResponsavel ? [{ valor: SEM_RESPONSAVEL, nome: 'Sem responsável' }] : []),
  ];
}

export function correspondeTecnico(chamado, filtro) {
  if (!filtro) return true;
  const equipe = tecnicosDoChamado(chamado);
  if (filtro === SEM_RESPONSAVEL || filtro === '—') return equipe.length === 0;
  // URLs antigas guardavam o nome; as novas guardam a identidade do técnico.
  return equipe.some(t => t.valor === filtro || t.nome === filtro);
}
