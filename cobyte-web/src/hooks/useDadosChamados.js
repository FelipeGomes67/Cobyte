import { useCallback, useEffect, useSyncExternalStore } from 'react';
import { useAutenticacao } from './useAuth';
import api from '../services/api';
import { criarCacheRecursos } from '../utils/cacheRecursos';

const cache = criarCacheRecursos();
const revisoes = new Map();
const consultas = new Map();
async function consultarRevisao(sessao) {
  if (!consultas.has(sessao)) consultas.set(sessao, api.get('/chamados/revisao')
    .then(({ data }) => {
      if (typeof data?.revisao !== 'string') throw new Error('Revisão de chamados inválida.');
      const anterior = revisoes.get(sessao);
      revisoes.set(sessao, data.revisao);
      if (anterior !== data.revisao) cache.invalidar(sessao);
    }).finally(() => consultas.delete(sessao)));
  return consultas.get(sessao);
}
export function useDadosChamados(recurso, buscar, tentativa = 0) {
  const { usuario } = useAutenticacao();
  const sessao = [usuario?.id, usuario?.perfil, usuario?.empresaId].join(':') + '|';
  const chave = sessao + recurso;
  const assinar = useCallback(ouvir => cache.assinar(chave, ouvir), [chave]);
  const ler = useCallback(() => cache.ler(chave), [chave]);
  const estado = useSyncExternalStore(assinar, ler);
  useEffect(() => {
    if (!usuario?.id) return;
    let ativo = true, verificando = false, falhas = 0, timer;
    void cache.carregar(chave, buscar);
    async function verificar() {
      if (!ativo || verificando) return;
      verificando = true;
      if (!document.hidden) {
        try { await consultarRevisao(sessao); cache.repetirFalhas(sessao); falhas = 0; }
        catch { falhas = Math.min(falhas + 1, 3); }
      }
      verificando = false;
      if (ativo) timer = setTimeout(verificar, 5000 * (2 ** falhas));
    }
    function voltar() {
      if (!document.hidden) {
        clearTimeout(timer);
        // Também tenta novamente após recuperar a conexão, mesmo sem revisão nova.
        void cache.carregar(chave, buscar);
        void verificar();
      }
    }
    function invalidar() { cache.invalidar(sessao); }
    void verificar();
    window.addEventListener('focus', voltar);
    window.addEventListener('online', voltar);
    document.addEventListener('visibilitychange', voltar);
    window.addEventListener('cobyte-chamados-atualizados', invalidar);
    return () => {
      ativo = false; clearTimeout(timer);
      window.removeEventListener('focus', voltar);
      window.removeEventListener('online', voltar);
      document.removeEventListener('visibilitychange', voltar);
      window.removeEventListener('cobyte-chamados-atualizados', invalidar);
    };
  }, [chave, sessao, buscar, tentativa, usuario?.id]);
  return estado;
}
