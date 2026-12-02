export function validarPaginaGestao(dados, validarItem) {
  if (!dados || !Array.isArray(dados.content) || !Number.isInteger(dados.totalElements) || dados.totalElements < 0
      || !Number.isInteger(dados.totalPages) || dados.totalPages < 0 || !Number.isInteger(dados.number) || dados.number < 0
      || !dados.content.every(validarItem)) throw new Error('Não foi possível interpretar os dados da administração. Tente novamente.');
  return dados;
}

const texto = valor => typeof valor === 'string';
const numero = valor => Number.isFinite(valor) && valor >= 0;
export const validarDesempenho = d => d && Number.isInteger(d.tecnicoId) && texto(d.nome) && typeof d.ativo === 'boolean'
  && ['chamados', 'concluidos', 'ativos', 'avaliacoes', 'comSla', 'noPrazo'].every(c => numero(d[c]))
  && (d.media === null || Number.isFinite(d.media) && d.media >= 1 && d.media <= 5);
export const validarAvaliacao = d => d && texto(d.chamadoId) && texto(d.protocolo) && texto(d.titulo)
  && texto(d.solicitante) && Number.isInteger(d.nota) && d.nota >= 1 && d.nota <= 5 && texto(d.avaliadoEm)
  && (d.comentario === null || texto(d.comentario)) && Array.isArray(d.tecnicos)
  && d.tecnicos.every(t => t && Number.isInteger(t.id) && texto(t.nome));
export const validarAuditoria = d => d && Number.isInteger(d.id) && texto(d.autorNome) && texto(d.autorPerfil)
  && texto(d.acao) && texto(d.entidade) && texto(d.referencia) && texto(d.ocorridoEm)
  && ['antes', 'depois'].every(c => d[c] === null || texto(d[c]));

export function formatarDadosAuditoria(valor) {
  if (valor === null) return 'Sem valor';
  try {
    const dados = JSON.parse(valor);
    return descrever(dados);
  } catch { return valor; }
}

const campos = { resolucaoId: 'Identificador da resolução', descricaoSolucao: 'Descrição da solução', anexos: 'Arquivos',
  nome: 'Nome', perfil: 'Perfil', acessoLiberado: 'Acesso liberado', status: 'Status', criacao: 'Criação',
  prioridade: 'Prioridade', categoria: 'Categoria', responsavel: 'Responsável', tecnicos: 'Técnicos', avaliacao: 'Nota',
  motivoCancelamento: 'Motivo do cancelamento', titulo: 'Título', idPublico: 'Identificador público',
  prazoPrimeiraResposta: 'Prazo da primeira resposta', prazoResolucao: 'Prazo de resolução', primeiraRespostaEm: 'Primeira resposta',
  instrucoesIa: 'Diretrizes da IA', politica: 'Política de SLA', personalizada: 'Personalizada',
  minutosPrimeiraResposta: 'Minutos para primeira resposta', minutosResolucao: 'Minutos para resolução',
  dados: 'Dados do assistente', ramo: 'Ramo de atuação', ramoOutro: 'Outro ramo', regimeOperacao: 'Regime de funcionamento',
  sistemasCriticos: 'Sistemas essenciais', sistemasInternos: 'Sistemas internos', informacoesAdicionais: 'Informações adicionais',
  categoriaSugerida: 'Categoria sugerida', prioridadeSugerida: 'Prioridade sugerida', justificativa: 'Justificativa',
  mensagemId: 'Identificador da mensagem', notaInterna: 'Nota interna', tipo: 'Tipo', triagem: 'Triagem' };
function descrever(dados, nivel = 0) {
  if (dados === null) return 'Sem valor';
  if (typeof dados === 'boolean') return dados ? 'Sim' : 'Não';
  if (typeof dados !== 'object') return String(dados);
  return Object.entries(dados).map(([campo, valor]) => {
    const complexo = valor !== null && typeof valor === 'object';
    return '  '.repeat(nivel) + (campos[campo] || campo) + ': ' + (complexo ? '\n' : '') + descrever(valor, nivel + 1);
  }).join('\n');
}
export const dataGestao = valor => {
  const data = new Date(valor);
  return Number.isNaN(data.getTime()) ? 'Data indisponível' : data.toLocaleString('pt-BR');
};

