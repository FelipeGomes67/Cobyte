import { useState } from 'react';
import { useAutenticacao } from '../hooks/useAuth';
import { useConsultaGestao } from '../hooks/useConsultaGestao';
import { listarAuditoriaEmpresa } from '../services/gestaoAtendimentoService';
import { formatarDadosAuditoria, dataGestao } from '../utils/dadosGestao';
import ListaGestao from '../components/common/ListaGestao';
import '../css/GestaoAtendimento.css';

const tipos = { CHAMADO: 'Chamados', USUARIO: 'Usuários', SLA: 'Políticas de SLA', DIRETRIZES_IA: 'Diretrizes da IA', ASSISTENTE_IA: 'Assistente da empresa' };
const acoes = {
  RESOLUCAO_REGISTRADA: 'Evidência de resolução registrada',
  USUARIO_CRIADO: 'Usuário criado', CADASTRO_SOLICITADO: 'Cadastro solicitado', USUARIO_APROVADO: 'Usuário aprovado',
  ACESSO_LIBERADO: 'Acesso liberado', ACESSO_BLOQUEADO: 'Acesso bloqueado', PERFIL_ALTERADO: 'Perfil alterado',
  CHAMADO_ALTERADO: 'Chamado alterado', STATUS_ALTERADO: 'Status alterado', MENSAGEM_CRIADA: 'Mensagem registrada',
  PRAZOS_CLASSIFICACAO_ALTERADOS: 'Prazos e classificação atualizados', PRAZOS_ALTERADOS: 'Prazos atualizados',
  CANCELAMENTO: 'Cancelamento registrado', CANCELAMENTO_IA: 'Cancelamento pela IA', TRIAGEM_IA: 'Triagem automática',
  RETRIAGEM_IA: 'Nova triagem solicitada', CHAMADO_EXCLUIDO: 'Chamado excluído', SLA_ALTERADO: 'SLA alterado',
  SLA_RESTAURADO: 'SLA restaurado', DIRETRIZES_ALTERADAS: 'Diretrizes da IA alteradas', ASSISTENTE_ALTERADO: 'Dados do assistente alterados',
};
export default function AuditoriaEmpresa() {
  const { usuario } = useAutenticacao();
  const [filtros, setFiltros] = useState({ page: 0, entidade: '', autorId: '', inicio: '', fim: '' });
  const estado = useConsultaGestao(listarAuditoriaEmpresa, Object.fromEntries(Object.entries(filtros).filter(([, v]) => v !== '')));
  const alterar = (campo, valor) => setFiltros(f => ({ ...f, [campo]: valor, page: 0 }));
  return <div className="gestao-page">
    <header className="page-heading"><div><div className="eyebrow">{usuario.empresaNome || 'Sua empresa'}</div>
      <h1>Auditoria da empresa</h1><p>Quem alterou, o que mudou e quando aconteceu dentro da sua organização.</p></div></header>
    <p className="gestao-explicacao">Os registros são gerados a partir da ativação desta funcionalidade. Alterações automáticas são identificadas como Sistema Cobyte. A exclusão de um chamado preserva sua auditoria.</p>
    <form className="gestao-filtros panel" onSubmit={e => e.preventDefault()} aria-label="Filtros de auditoria">
      <label>Tipo<select value={filtros.entidade} onChange={e => alterar('entidade', e.target.value)}><option value="">Todos os tipos</option>{Object.entries(tipos).map(([v, nome]) => <option key={v} value={v}>{nome}</option>)}</select></label>
      <label>De<input type="date" value={filtros.inicio} max={filtros.fim || undefined} onChange={e => alterar('inicio', e.target.value)} /></label>
      <label>Até<input type="date" value={filtros.fim} min={filtros.inicio || undefined} onChange={e => alterar('fim', e.target.value)} /></label>
      <button type="button" className="secondary-button" onClick={() => setFiltros({ page: 0, entidade: '', autorId: '', inicio: '', fim: '' })}>Limpar filtros</button>
      {filtros.autorId && <p className="gestao-filtro-ativo">Filtrando pelo autor #{filtros.autorId}. <button type="button" onClick={() => alterar('autorId', '')}>Mostrar todos os autores</button></p>}
    </form>
    <ListaGestao estado={estado} page={filtros.page} onPage={p => setFiltros(f => ({ ...f, page: p }))} nome="Registros de auditoria">
      <div className="gestao-registros">{estado.dados?.content.map(r => <article className="gestao-auditoria" key={r.id}>
        <div className="gestao-tecnico-topo"><div><span className="gestao-protocolo">{tipos[r.entidade] || r.entidade} · {r.referencia}</span><h2>{acoes[r.acao] || r.acao}</h2></div><time dateTime={r.ocorridoEm}>{dataGestao(r.ocorridoEm)}</time></div>
        <p>Por <strong>{r.autorNome}</strong> · {r.autorPerfil}{r.autorId && <button className="gestao-filtrar-autor" type="button" onClick={() => alterar('autorId', r.autorId)}>Ver ações deste autor</button>}</p>
        <details><summary>Ver valores anteriores e novos</summary><div className="gestao-comparacao">
          <div><h3>Antes</h3><pre>{formatarDadosAuditoria(r.antes)}</pre></div><div><h3>Depois</h3><pre>{formatarDadosAuditoria(r.depois)}</pre></div>
        </div></details>
      </article>)}</div>
    </ListaGestao>
  </div>;
}
