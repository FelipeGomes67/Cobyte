/**
 * Executa os DELETEs já autorizados pelo usuário, um por vez.
 * A API continua validando o ADMIN e a empresa em cada chamado.
 */
export async function excluirChamadosEmLote(chamados, excluir, aoProgresso = () => {}) {
  if (!Array.isArray(chamados) || chamados.some(c => c?.id == null || !String(c.id).trim())) {
    throw new TypeError('Seleção de chamados inválida.');
  }
  const unicos = [...new Map(chamados.map(c => [String(c.id), { id: String(c.id), protocolo: c.protocolo || String(c.id) }])).values()];
  const resultado = { removidos: [], falhas: [], avisos: [] };
  for (let indice = 0; indice < unicos.length; indice++) {
    const chamado = unicos[indice];
    let interromper = false;
    try {
      const resposta = await excluir(chamado.id);
      resultado.removidos.push({ ...chamado, jaAusente: false });
      for (const mensagem of Array.isArray(resposta?.data?.avisos) ? resposta.data.avisos : []) {
        if (typeof mensagem === 'string' && mensagem.trim()) resultado.avisos.push({ ...chamado, mensagem });
      }
    } catch (erro) {
      const status = erro?.status ?? erro?.response?.status;
      if (status === 404) {
        resultado.removidos.push({ ...chamado, jaAusente: true });
      } else {
        resultado.falhas.push({
          ...chamado,
          mensagem: erro?.response?.data?.mensagem || erro?.response?.data?.detail
            || erro?.message || 'Não foi possível confirmar a exclusão.',
        });
        interromper = status === 401 || status == null;
      }
    }
    aoProgresso({ processados: indice + 1, total: unicos.length });
    if (interromper) {
      for (const restante of unicos.slice(indice + 1)) {
        resultado.falhas.push({ ...restante, mensagem: 'Não processado: a sessão ou a conexão precisa ser restabelecida.' });
      }
      break;
    }
  }
  return resultado;
}
