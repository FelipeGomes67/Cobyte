import { useState } from 'react';
import { Link } from 'react-router-dom';
import { Star, Users } from 'lucide-react';
import { useAutenticacao } from '../hooks/useAuth';
import { useConsultaGestao } from '../hooks/useConsultaGestao';
import { listarDesempenhoSuportes, listarAvaliacoesEmpresa } from '../services/gestaoAtendimentoService';
import ListaGestao from '../components/common/ListaGestao';
import { dataGestao } from '../utils/dadosGestao';
import '../css/GestaoAtendimento.css';

export default function QualidadeAtendimento() {
  const { usuario } = useAutenticacao();
  const [paginaEquipe, setPaginaEquipe] = useState(0);
  const [filtros, setFiltros] = useState({ page: 0, tecnicoId: '', nota: '', inicio: '', fim: '' });
  const [nomeTecnico, setNomeTecnico] = useState('');
  const equipe = useConsultaGestao(listarDesempenhoSuportes, { page: paginaEquipe });
  const avaliacoes = useConsultaGestao(listarAvaliacoesEmpresa, Object.fromEntries(Object.entries(filtros).filter(([, v]) => v !== '')));
  const alterar = (campo, valor) => setFiltros(f => ({ ...f, [campo]: valor, page: 0 }));
  return <div className="gestao-page">
    <header className="page-heading"><div><div className="eyebrow">{usuario.empresaNome || 'Sua empresa'}</div>
      <h1>Qualidade do atendimento</h1><p>Avaliações dos clientes e desempenho da equipe de suporte da sua empresa.</p></div></header>
    <div className="gestao-secao"><Users size={22} aria-hidden="true" /><h2>Desempenho por técnico</h2></div>
    <p className="gestao-explicacao">Consolidado de todo o período. A nota de um chamado conta uma vez para cada técnico participante, incluindo o responsável. Técnicos sem avaliações aparecem sem média.</p>
    <ListaGestao estado={equipe} page={paginaEquipe} onPage={setPaginaEquipe} nome="Equipe de suporte">
      <div className="gestao-equipe">{equipe.dados?.content.map(t => <article className="gestao-tecnico" key={t.tecnicoId}>
        <div className="gestao-tecnico-topo"><div><h3>{t.nome}</h3><span>{t.ativo ? 'Suporte ativo' : 'Acesso desativado'}</span></div>
          <div className="gestao-nota"><Star size={18} aria-hidden="true" />{t.media === null ? 'Sem nota' : t.media.toLocaleString('pt-BR', { maximumFractionDigits: 2 }) + ' / 5'}</div></div>
        <dl><div><dt>Avaliações</dt><dd>{t.avaliacoes}</dd></div><div><dt>Chamados</dt><dd>{t.chamados}</dd></div>
          <div><dt>Concluídos</dt><dd>{t.concluidos}</dd></div><div><dt>Em aberto</dt><dd>{t.ativos}</dd></div>
          <div><dt>Resolução dentro do SLA</dt><dd>{t.comSla ? (t.noPrazo * 100 / t.comSla).toLocaleString('pt-BR', { maximumFractionDigits: 1 }) + '%' : 'Sem dados'}</dd></div></dl>
        <button className="secondary-button" type="button" onClick={() => { alterar('tecnicoId', t.tecnicoId); setNomeTecnico(t.nome); document.getElementById('gestao-avaliacoes')?.scrollIntoView({ behavior: 'smooth' }); }}>Ver avaliações de {t.nome}</button>
      </article>)}</div>
    </ListaGestao>
    <div className="gestao-secao" id="gestao-avaliacoes"><Star size={22} aria-hidden="true" /><h2>Avaliações dos chamados</h2></div>
    <form className="gestao-filtros panel" onSubmit={e => e.preventDefault()} aria-label="Filtros de avaliações">
      <label>Nota<select value={filtros.nota} onChange={e => alterar('nota', e.target.value)}><option value="">Todas</option>{[5, 4, 3, 2, 1].map(n => <option key={n} value={n}>{n} {n === 1 ? 'estrela' : 'estrelas'}</option>)}</select></label>
      <label>De<input type="date" value={filtros.inicio} max={filtros.fim || undefined} onChange={e => alterar('inicio', e.target.value)} /></label>
      <label>Até<input type="date" value={filtros.fim} min={filtros.inicio || undefined} onChange={e => alterar('fim', e.target.value)} /></label>
      <button className="secondary-button" type="button" onClick={() => { setFiltros({ page: 0, tecnicoId: '', nota: '', inicio: '', fim: '' }); setNomeTecnico(''); }}>Limpar filtros</button>
      {filtros.tecnicoId && <p className="gestao-filtro-ativo">Técnico: <strong>{nomeTecnico}</strong> <button type="button" onClick={() => { alterar('tecnicoId', ''); setNomeTecnico(''); }}>Mostrar toda a equipe</button></p>}
    </form>
    <ListaGestao estado={avaliacoes} page={filtros.page} onPage={p => setFiltros(f => ({ ...f, page: p }))} nome="Avaliações">
      <div className="gestao-registros">{avaliacoes.dados?.content.map(a => <article className="gestao-avaliacao" key={a.chamadoId}>
        <div className="gestao-tecnico-topo"><div><Link className="gestao-protocolo" to={'/admin/chamados/' + encodeURIComponent(a.chamadoId)}>{a.protocolo}</Link><h3>{a.titulo}</h3></div>
          <span className="gestao-nota" aria-label={'Nota ' + a.nota + ' de 5'}><Star size={18} aria-hidden="true" />{a.nota} / 5</span></div>
        <p className="gestao-comentario">{a.comentario || 'Sem comentário.'}</p>
        <div className="gestao-metadados"><span>Cliente: {a.solicitante}</span><span>Equipe: {a.tecnicos.map(t => t.nome).join(', ') || 'Sem técnico atribuído'}</span><time dateTime={a.avaliadoEm}>{dataGestao(a.avaliadoEm)}</time></div>
      </article>)}</div>
    </ListaGestao>
  </div>;
}
