const AVISOS_NO_SITE = ' Os avisos no sino do site continuam disponíveis.';

export function mensagemErroWebPush(erro, { acao = 'ativar', permissao } = {}) {
  const nome = erro?.name;
  const mensagem = erro?.message || '';
  if (nome === 'NotAllowedError' || permissao === 'denied') {
    return 'As notificações estão bloqueadas para este site. Abra as permissões do site no navegador, permita as notificações e tente novamente.' + AVISOS_NO_SITE;
  }
  if (nome === 'NotSupportedError' || nome === 'SecurityError') {
    return 'Este navegador não permitiu usar as notificações. Abra o site por uma conexão segura (HTTPS) e confira se o recurso está disponível e permitido nas configurações do navegador.' + AVISOS_NO_SITE;
  }
  if (mensagem === 'As chaves Web Push ainda não foram configuradas no servidor.'
      || nome === 'InvalidAccessError' || nome === 'InvalidCharacterError' || nome === 'InvalidStateError') {
    return 'Não foi possível preparar as notificações deste dispositivo. Tente novamente mais tarde. Se o problema continuar, avise o suporte para verificar a configuração das notificações.' + AVISOS_NO_SITE;
  }
  const operacao = acao === 'consultar' ? 'verificar as notificações deste dispositivo'
    : acao === 'desativar' ? 'confirmar a desativação das notificações' : 'ativar as notificações neste navegador';
  if (erro?.response || erro?.code === 'ERR_NETWORK') {
    return 'Não foi possível ' + operacao + '. Confira sua conexão e tente novamente em instantes.' + AVISOS_NO_SITE;
  }
  return 'Não foi possível ' + operacao + '. Confira a permissão de notificações deste site, reinicie ou atualize o navegador e tente novamente. Uma restrição do navegador ou da rede pode impedir a conexão. Se continuar, teste outra rede ou navegador.' + AVISOS_NO_SITE;
}
