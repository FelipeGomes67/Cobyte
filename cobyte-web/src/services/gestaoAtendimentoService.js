import api from './api';
import { validarPaginaGestao, validarDesempenho, validarAvaliacao, validarAuditoria } from '../utils/dadosGestao';

async function consultar(caminho, params, signal, validar) {
  const { data } = await api.get('/admin/' + caminho, { params, signal });
  return validarPaginaGestao(data, validar);
}
export const listarDesempenhoSuportes = (params, signal) => consultar('suportes/desempenho', params, signal, validarDesempenho);
export const listarAvaliacoesEmpresa = (params, signal) => consultar('avaliacoes', params, signal, validarAvaliacao);
export const listarAuditoriaEmpresa = (params, signal) => consultar('auditoria', params, signal, validarAuditoria);
