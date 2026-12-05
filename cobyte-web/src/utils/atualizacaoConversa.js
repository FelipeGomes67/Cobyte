export async function carregarAtualizacaoConversa(cliente, id, { signal } = {}) {
  const rota = '/chamados/' + encodeURIComponent(id);
  const [chamado, mensagens] = await Promise.all([
    cliente.get(rota, { signal }),
    cliente.get(rota + '/mensagens', { signal }),
  ]);
  if (String(chamado.data?.id) !== String(id) || !Array.isArray(mensagens.data)
      || mensagens.data.some(m => !m || typeof m !== 'object' || Array.isArray(m))) {
    throw new Error('Resposta da conversa inválida.');
  }
  return { ...chamado.data, historicoMensagens: mensagens.data };
}

export function mesclarAtualizacaoConversa(anterior, dados) {
  return { ...anterior, ...dados, anexos: anterior?.anexos || [] };
}

/** Uma consulta por vez; navegação e alterações confirmadas invalidam respostas antigas. */
export function acompanharConversa({
  controle, consultar, aoReceber, aoFalhar, visivel,
  intervaloMs = 3000, agendar = setTimeout, cancelar = clearTimeout,
}) {
  let ativo = true, consultando = false, repetir = false, timer;
  function programar() {
    cancelar(timer);
    if (ativo) timer = agendar(() => { void atualizar(); }, intervaloMs);
  }
  async function atualizar() {
    if (!ativo || !controle.ativo) return;
    cancelar(timer);
    if (!visivel()) { programar(); return; }
    if (consultando) { repetir = true; return; }
    consultando = true;
    const leitura = controle.iniciarLeitura();
    try {
      const dados = await consultar(leitura.signal);
      if (ativo && leitura.vigente()) aoReceber(dados);
    } catch (erro) {
      if (ativo && leitura.vigente()) aoFalhar(erro);
    } finally {
      consultando = false;
      if (ativo) {
        if (repetir) { repetir = false; void atualizar(); }
        else programar();
      }
    }
  }
  programar();
  return {
    atualizar,
    encerrar() { ativo = false; cancelar(timer); controle.invalidar(); },
  };
}
