import { useState } from 'react';
import { Clock3, ShieldCheck, Sparkles, Ticket, Users } from 'lucide-react';
import { useAutenticacao } from '../hooks/useAuth';
import { useConsultaGestao } from '../hooks/useConsultaGestao';
import { listarAuditoriaEmpresa } from '../services/gestaoAtendimentoService';
import { formatarDadosAuditoria, dataGestao } from '../utils/dadosGestao';
import ListaGestao from '../components/common/ListaGestao';
import '../css/GestaoAtendimento.css';

const tipos = { CHAMADO: 'Chamados', USUARIO: 'Usuários', SLA: 'Políticas de SLA', DIRETRIZES_IA: 'Diretrizes da IA', ASSISTENTE_IA: 'Assistente da empresa' };
const icones = { CHAMADO: Ticket, USUARIO: Users, SLA: Clock3, DIRETRIZES_IA: Sparkles, ASSISTENTE_IA: Sparkles };
const perfis = { ADMIN: 'Administrador', SUPORTE: 'Suporte', CLIENTE: 'Cliente', SUPER_ADMIN: 'Superadministrador', SISTEMA: 'Automático' };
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
  const [nomeAutor, setNomeAutor] = useState('');
  const estado = useConsultaGestao(listarAuditoriaEmpresa, Object.fromEntries(Object.entries(filtros).filter(([, v]) => v !== '')));
  const alterar = (campo, valor) => setFiltros(f => ({ ...f, [campo]: valor, page: 0 }));
  function limparFiltros() {
    setFiltros({ page: 0, entidade: '', autorId: '', inicio: '', fim: '' });
    setNomeAutor('');
  }
  return <div className="gestao-page">
    <header className="page-heading"><div><div className="eyebrow">{usuario.empresaNome || 'Sua empresa'}</div>
      <h1>Auditoria da empresa</h1><p>Acompanhe quem fez cada alteração e consulte os detalhes.</p></div></header>
    <aside className="gestao-aviso"><ShieldCheck size={20} aria-hidden="true" /><p>As atividades são registradas desde a ativação da auditoria. O histórico é preservado mesmo quando um chamado é excluído.</p></aside>
    <form className="gestao-filtros panel" onSubmit={e => e.preventDefault()} aria-label="Filtros de auditoria">
      <label>Tipo<select value={filtros.entidade} onChange={e => alterar('entidade', e.target.value)}><option value="">Todos os tipos</option>{Object.entries(tipos).map(([v, nome]) => <option key={v} value={v}>{nome}</option>)}</select></label>
      <label>De<input type="date" value={filtros.inicio} max={filtros.fim || undefined} onChange={e => alterar('inicio', e.target.value)} /></label>
      <label>Até<input type="date" value={filtros.fim} min={filtros.inicio || undefined} onChange={e => alterar('fim', e.target.value)} /></label>
      <button type="button" className="secondary-button" onClick={limparFiltros}>Limpar filtros</button>
      {filtros.autorId && <div className="gestao-filtro-ativo"><span>Autor: <strong>{nomeAutor}</strong></span>
        <button type="button" onClick={() => { alterar('autorId', ''); setNomeAutor(''); }}>Mostrar todos os autores</button></div>}
    </form>
    <div className="gestao-cabecalho-secao"><div><h2>Histórico de atividades</h2><p>Consulte o responsável, o horário e os valores de cada alteração.</p></div></div>
    <ListaGestao estado={estado} page={filtros.page} onPage={p => setFiltros(f => ({ ...f, page: p }))} nome="Registros de auditoria">
      <div className="gestao-registros">{estado.dados?.content.map(r => {
        const Icone = icones[r.entidade] || Clock3;
        return <article className="gestao-auditoria" key={r.id}>
          <div className="gestao-auditoria-cabecalho">
            <span className="gestao-icone-evento" aria-hidden="true"><Icone size={19} /></span>
            <div className="gestao-evento"><span className="gestao-protocolo">{tipos[r.entidade] || r.entidade} · {r.referencia}</span><h3>{acoes[r.acao] || r.acao}</h3></div>
            <time dateTime={r.ocorridoEm}>{dataGestao(r.ocorridoEm)}</time>
          </div>
          <div className="gestao-autor"><span>Por <strong>{r.autorNome}</strong><span className="gestao-perfil">{perfis[r.autorPerfil] || r.autorPerfil}</span></span>
            {r.autorId && <button className="gestao-filtrar-autor" type="button" aria-label={'Ver ações de ' + r.autorNome} onClick={() => { alterar('autorId', r.autorId); setNomeAutor(r.autorNome); }}>Ver ações deste autor</button>}</div>
          <details><summary>Ver valores anteriores e novos</summary><div className="gestao-comparacao">
            <div><h4>Antes da alteração</h4><pre>{formatarDadosAuditoria(r.antes)}</pre></div><div><h4>Depois da alteração</h4><pre>{formatarDadosAuditoria(r.depois)}</pre></div>
          </div></details>
        </article>;
      })}</div>
    </ListaGestao>
  </div>;
}
