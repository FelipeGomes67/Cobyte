// Uma alteração confirmada invalida todas as leituras iniciadas antes dela.
export function criarControleDetalheChamado(chave) {
  let versao = 0;
  let ativo = true;
  let requisicao;
  function invalidar() {
    versao++;
    requisicao?.abort();
  }
  return {
    chave,
    get ativo() { return ativo; },
    invalidar,
    iniciarLeitura() {
      invalidar();
      const atual = versao;
      requisicao = new AbortController();
      return { signal: requisicao.signal, vigente: () => ativo && versao === atual };
    },
    encerrar() { ativo = false; invalidar(); },
  };
}
