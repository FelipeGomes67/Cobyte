import axios from 'axios';
import { criarResolvedorApi, urlComApi, usaNgrok, falhaDeDisponibilidade, podeRepetirConsulta } from '../utils/resolvedorApi';

export const CHAVE_TOKEN = 'cobyte-token';
export const EVENTO_SESSAO_EXPIRADA = 'cobyte-sessao-expirada';

// Remove o token remanescente das versões anteriores sem encerrar a sessão Cobyte.
try { globalThis.localStorage?.removeItem('labware-token'); }
catch { /* A limpeza não deve impedir a inicialização quando o armazenamento está bloqueado. */ }

const resolvedor = criarResolvedorApi(import.meta.env.VITE_API_URL);
export let API_BASE_URL = resolvedor.urls[0];
export let URL_API = urlComApi(API_BASE_URL);

function selecionarBase(base) {
  API_BASE_URL = base;
  URL_API = urlComApi(base);
  api.defaults.baseURL = base;
  return base;
}

export async function resolverUrlApi() {
  return selecionarBase(await resolvedor.resolver());
}

export function obterToken() {
  return localStorage.getItem(CHAVE_TOKEN);
}

export function salvarToken(token) {
  if (token) {
    localStorage.setItem(CHAVE_TOKEN, token);
  }
}

export function removerToken() {
  localStorage.removeItem(CHAVE_TOKEN);
  localStorage.removeItem('token');
  localStorage.removeItem('cobyte-demo-session-v2');
}

export const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json',
  },
});

// Interceptor de requisição: normaliza rotas /api e injeta Authorization: Bearer <token>
api.interceptors.request.use(
  async config => {
    config.baseURL = await resolverUrlApi();
    if (config.signal?.aborted) throw new axios.CanceledError();
    config.headers = axios.AxiosHeaders.from(config.headers);
    if (usaNgrok(config.baseURL)) config.headers.set('ngrok-skip-browser-warning', '1');
    else config.headers.delete('ngrok-skip-browser-warning');
    const baseUrlHasApi = config.baseURL?.endsWith('/api') || config.baseURL?.endsWith('/api/');
    const urlStartsWithApi = config.url?.startsWith('/api/') || config.url === '/api';

    if (baseUrlHasApi && urlStartsWithApi) {
      config.url = config.url.replace(/^\/api/, '');
    } else if (!baseUrlHasApi && !urlStartsWithApi && config.url && !config.url.startsWith('http')) {
      config.url = `/api${config.url.startsWith('/') ? '' : '/'}${config.url}`;
    }

    const token = obterToken();
    if (token && config.autenticada !== false) {
      if (config.headers && typeof config.headers.set === 'function') {
        config.headers.set('Authorization', `Bearer ${token}`);
      } else {
        config.headers = config.headers || {};
        config.headers.Authorization = `Bearer ${token}`;
      }
    }
    return config;
  },
  erro => Promise.reject(erro)
);

// Interceptor de resposta: tratamento centralizado de erros e expiração de sessão
api.interceptors.response.use(
  resposta => {
    const metodo = resposta.config?.method?.toLowerCase();
    if (resposta.config?.notificarAtualizacaoChamados !== false && metodo && metodo !== 'get' && /\/chamados(?:\/|$)/.test(resposta.config?.url || '')) {
      window.dispatchEvent(new Event('cobyte-chamados-atualizados'));
    }
    return resposta;
  },
  async falha => {
    if (falhaDeDisponibilidade(falha)) {
      const novaBase = selecionarBase(await resolvedor.redescobrir(falha.config?.baseURL));
      if (podeRepetirConsulta(falha.config, novaBase)) {
        return api.request({ ...falha.config, baseURL: novaBase, cobyteConsultaRepetida: true });
      }
    }
    if (axios.isCancel(falha)) return Promise.reject(falha);
    const resposta = falha.response;

    // Se receber 401 e a rota exigia autenticação, desloga e dispara evento de sessão expirada
    if (falha.config?.autenticada !== false && resposta?.status === 401) {
      removerToken();
      window.dispatchEvent(new Event(EVENTO_SESSAO_EXPIRADA));
    }

    let mensagem = 'Ocorreu um erro inesperado. Tente novamente mais tarde.';

    if (resposta) {
      const dados = resposta.data;
      if (resposta.status === 429) {
        const segundos = Number(resposta.headers?.['retry-after']);
        mensagem = segundos > 0 ? `Muitas tentativas. Tente novamente em ${segundos} s.` : 'Muitas tentativas. Aguarde e tente novamente.';
      } else if (dados?.campos && Array.isArray(dados.campos) && dados.campos.length > 0) {
        mensagem = dados.campos.map(c => c.mensagem || `${c.campo} inválido`).join('. ');
      } else if (dados?.mensagem) {
        mensagem = dados.mensagem;
      } else if (resposta.status === 401) {
        mensagem = 'E-mail ou senha inválidos.';
      } else if (resposta.status === 403) {
        mensagem = typeof dados === 'string' && dados.includes('Invalid CORS request')
          ? 'A API bloqueou a origem deste acesso. Verifique a configuração de rede do servidor.'
          : 'Você não tem permissão para realizar esta operação.';
      } else if (resposta.status === 400) {
        mensagem = 'Dados inválidos. Verifique as informações preenchidas.';
      } else if (resposta.status === 409) {
        mensagem = 'E-mail já cadastrado.';
      } else if (resposta.status >= 500) {
        mensagem = 'Erro interno do servidor. Tente novamente mais tarde.';
      }
    } else if (falha.request) {
      mensagem = 'Não foi possível conectar ao servidor. Verifique se a API está ativa.';
    }

    const erro = new Error(mensagem);
    erro.status = resposta?.status;
    erro.response = resposta;
    return Promise.reject(erro);
  }
);

export default api;

