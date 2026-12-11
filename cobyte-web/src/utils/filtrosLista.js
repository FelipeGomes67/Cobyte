export function temFiltrosChamados(busca, filtros = {}, { ocultarEmpresa = false, ocultarFiltroResponsavel = false } = {}) {
  if (typeof busca === 'string' && busca.trim()) return true;
  return ['status', 'prioridade', 'origem', 'responsavel', 'empresa', 'inicio', 'fim', 'sla', 'mensagem']
    .some(campo => !(ocultarEmpresa && campo === 'empresa')
      && !(ocultarFiltroResponsavel && campo === 'responsavel')
      && typeof filtros[campo] === 'string' && Boolean(filtros[campo].trim()));
}
