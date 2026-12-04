export async function registrarChamadoEConfirmar({ criar, dados, notificar, navegar, ativo = () => true }) {
  const criado = await criar(dados);
  if (!ativo()) return criado;
  if (typeof criado?.id !== 'string' || !/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(criado.id)) {
    throw new Error('A API não confirmou o identificador do chamado. Confira a listagem antes de tentar enviar novamente.');
  }
  const cancelado = criado.status === 'CANCELADO';
  const protocolo = typeof criado.protocolo === 'string' && criado.protocolo.trim() ? criado.protocolo.trim() : '';
  notificar({
    tipo: cancelado ? 'aviso' : 'sucesso',
    titulo: cancelado ? 'Chamado registrado' : 'Chamado criado com sucesso!',
    mensagem: cancelado ? 'O chamado foi cancelado pela triagem. Confira o motivo nos detalhes.'
      : ['PENDENTE','PROCESSANDO'].includes(criado.triagemStatus) ? 'O chamado está salvo. A triagem por IA continuará em segundo plano.'
      : protocolo ? `O chamado ${protocolo} foi registrado. Você já pode acompanhar o atendimento.` : 'Você já pode acompanhar o atendimento nos detalhes.',
  });
  navegar('/chamados/' + encodeURIComponent(criado.id), { replace: true });
  return criado;
}
