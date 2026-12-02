export const CHAVE_API_ATIVA = 'cobyte_active_api_url';
const API_LOCAL = 'http://localhost:8080';

export function listarUrlsApi(valor) {
  const urls = [...new Set(String(valor || '').split(',').map(url => url.trim().replace(/\/+$/, '')).filter(Boolean))];
  return urls.length ? urls : [API_LOCAL];
}

export function urlComApi(base) {
  return base.endsWith('/api') ? base : base + '/api';
}

export function usaNgrok(base) {
  try { return /\.(?:ngrok-free\.(?:dev|app)|ngrok\.app)$/i.test(new URL(base).hostname); }
  catch { return false; }
}

function armazenamentoDaSessao() {
  try { return globalThis.sessionStorage; }
  catch { return null; }
}

/** A descoberta não usa o cliente autenticado: 401/403 são sinais de disponibilidade, não de sessão expirada. */
export function criarResolvedorApi(valor, {
  buscar = (url, opcoes) => globalThis.fetch(url, opcoes), armazenamento = armazenamentoDaSessao(),
  timeoutMs = 3000,
} = {}) {
  const urls = listarUrlsApi(valor);
  let ativa = null;
  let emCurso = null;

  function limparCache() {
    try { armazenamento?.removeItem(CHAVE_API_ATIVA); }
    catch { /* Navegação continua quando o navegador bloqueia sessionStorage. */ }
  }
  if (urls.length > 1) {
    try {
      const cache = armazenamento?.getItem(CHAVE_API_ATIVA);
      if (urls.includes(cache)) ativa = cache;
      else if (cache) limparCache();
    } catch { /* A escolha também pode ser mantida em memória. */ }
  }

  async function descobrir() {
    const controles = [];
    const testar = async base => {
      const controle = new AbortController();
      let temporizador;
      const limite = new Promise((_, rejeitar) => {
        temporizador = setTimeout(() => {
          controle.abort();
          rejeitar(new Error('Tempo de descoberta da API excedido'));
        }, timeoutMs);
      });
      controles.push({ controle, temporizador });
      try {
        const resposta = await Promise.race([buscar(urlComApi(base) + '/auth/me', {
          method: 'GET', signal: controle.signal, cache: 'no-store', credentials: 'omit',
          ...(usaNgrok(base) ? { headers: { 'ngrok-skip-browser-warning': '1' } } : {}),
        }), limite]);
        if (resposta.status > 0 && resposta.status < 500 && resposta.status !== 404) return base;
        throw new Error('Túnel indisponível');
      } finally { clearTimeout(temporizador); }
    };
    try {
      const vencedora = await Promise.any(urls.map(testar));
      ativa = vencedora;
      try { armazenamento?.setItem(CHAVE_API_ATIVA, vencedora); }
      catch { /* Sem armazenamento, o cache em memória evita sondagens repetidas. */ }
      return vencedora;
    } catch {
      // Um fallback não é uma confirmação de disponibilidade: a próxima descoberta ainda pode escolher outro túnel.
      return urls[0];
    } finally {
      controles.forEach(({ controle, temporizador }) => { clearTimeout(temporizador); controle.abort(); });
    }
  }

  function resolver() {
    if (urls.length === 1) return Promise.resolve(urls[0]);
    if (ativa) return Promise.resolve(ativa);
    if (!emCurso) emCurso = descobrir().finally(() => { emCurso = null; });
    return emCurso;
  }

  function redescobrir(urlFalhou) {
    if (urls.length === 1) { limparCache(); return resolver(); }
    // Uma resposta atrasada do túnel anterior não invalida uma escolha mais recente.
    if (ativa && urlFalhou && ativa !== urlFalhou) return Promise.resolve(ativa);
    ativa = null;
    limparCache();
    return resolver();
  }

  return { urls: Object.freeze(urls), resolver, redescobrir };
}

export function falhaDeDisponibilidade(erro) {
  if (erro?.code === 'ERR_CANCELED' || erro?.config?.signal?.aborted) return false;
  return [502, 503, 504].includes(erro?.response?.status) || Boolean(!erro?.response && erro?.request);
}

export function podeRepetirConsulta(config, novaBase) {
  return config && !config.signal?.aborted && !config.cobyteConsultaRepetida && novaBase !== config.baseURL
    && ['get', 'head', 'options'].includes((config.method || 'get').toLowerCase());
}
