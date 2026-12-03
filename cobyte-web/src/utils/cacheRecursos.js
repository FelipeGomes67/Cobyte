// Cache limitado e isolado pela chave de sessão. Uma invalidação durante a consulta
// agenda outra leitura: respostas antigas nunca substituem uma alteração mais recente.
export function criarCacheRecursos(limite = 40) {
  const entradas = new Map();
  function entrada(chave) {
    if (!entradas.has(chave)) {
      for (const [id, e] of entradas) {
        if (entradas.size < limite) break;
        if (!e.ouvintes.size && !e.promise) entradas.delete(id);
      }
      entradas.set(chave, { estado: { data: null, loading: true, error: null }, ouvintes: new Set(), versao: 0 });
    }
    return entradas.get(chave);
  }
  function publicar(e, estado) {
    e.estado = estado;
    for (const ouvir of e.ouvintes) ouvir();
  }
  async function carregar(chave, buscar) {
    const e = entrada(chave);
    e.buscar = buscar;
    if (e.promise) return e.promise;
    const versao = e.versao;
    e.promise = (async () => {
      await Promise.resolve();
      try {
        const data = await buscar();
        if (e.versao === versao) publicar(e, { data, loading: false, error: null });
      } catch (erro) {
        if (e.versao === versao) publicar(e, { ...e.estado, loading: false, error: erro.message || 'Não foi possível atualizar os dados.' });
      } finally {
        e.promise = null;
        if (e.versao !== versao && e.ouvintes.size) void carregar(chave, e.buscar);
      }
    })();
    return e.promise;
  }
  return {
    ler: chave => entrada(chave).estado,
    assinar(chave, ouvir) {
      const e = entrada(chave); e.ouvintes.add(ouvir);
      return () => e.ouvintes.delete(ouvir);
    },
    carregar,
    repetirFalhas(prefixo) {
      for (const [chave, e] of entradas)
        if (chave.startsWith(prefixo) && e.estado.error && e.ouvintes.size && e.buscar)
          void carregar(chave, e.buscar);
    },
    invalidar(prefixo) {
      for (const [chave, e] of entradas) if (chave.startsWith(prefixo)) {
        e.versao++;
        if (e.ouvintes.size && e.buscar) void carregar(chave, e.buscar);
      }
    },
  };
}
