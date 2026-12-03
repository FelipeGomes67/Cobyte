import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ChevronRight, Info, Star, Users } from 'lucide-react';
import { useAutenticacao } from '../hooks/useAuth';
import { useConsultaGestao } from '../hooks/useConsultaGestao';
import { listarDesempenhoSuportes, listarAvaliacoesEmpresa } from '../services/gestaoAtendimentoService';
import ListaGestao from '../components/common/ListaGestao';
import { dataGestao } from '../utils/dadosGestao';
import '../css/GestaoAtendimento.css';

export default function QualidadeAtendimento() {
  const { usuario } = useAutenticacao();
  const [visualizacao, setVisualizacao] = useState('equipe');
  const [paginaEquipe, setPaginaEquipe] = useState(0);
  const [filtros, setFiltros] = useState({ page: 0, tecnicoId: '', nota: '', inicio: '', fim: '' });
  const [nomeTecnico, setNomeTecnico] = useState('');
  const equipe = useConsultaGestao(listarDesempenhoSuportes, { page: paginaEquipe });
  const avaliacoes = useConsultaGestao(listarAvaliacoesEmpresa, Object.fromEntries(Object.entries(filtros).filter(([, v]) => v !== '')));
  const alterar = (campo, valor) => setFiltros(f => ({ ...f, [campo]: valor, page: 0 }));
  function verAvaliacoes(tecnico) {
    alterar('tecnicoId', tecnico.tecnicoId);
    setNomeTecnico(tecnico.nome);
    setVisualizacao('avaliacoes');
    requestAnimationFrame(() => {
      const titulo = document.getElementById('gestao-avaliacoes');
      titulo?.focus({ preventScroll: true });
      titulo?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    });
  }
  function limparFiltros() {
    setFiltros({ page: 0, tecnicoId: '', nota: '', inicio: '', fim: '' });
    setNomeTecnico('');
  }
  return <div className="gestao-page">
    <header className="page-heading"><div><div className="eyebrow">{usuario.empresaNome || 'Sua empresa'}</div>
      <h1>Qualidade do atendimento</h1><p>Acompanhe o desempenho da equipe e a opinião dos clientes.</p></div></header>
    <div className="gestao-visualizacoes" role="group" aria-label="Visualização de qualidade">
      <button type="button" aria-pressed={visualizacao === 'equipe'} onClick={() => setVisualizacao('equipe')}>
        <Users size={18} aria-hidden="true" />Equipe de suporte
      </button>
      <button type="button" aria-pressed={visualizacao === 'avaliacoes'} onClick={() => setVisualizacao('avaliacoes')}>
        <Star size={18} aria-hidden="true" />Avaliações dos clientes
      </button>
    </div>
    {visualizacao === 'equipe' ? <section className="gestao-conteudo" aria-labelledby="gestao-equipe-titulo">
      <div className="gestao-cabecalho-secao"><div><h2 id="gestao-equipe-titulo">Desempenho da equipe</h2>
        <p>Veja a nota recebida, o volume de atendimentos e o cumprimento dos prazos.</p></div>
        <span className="gestao-periodo">Todo o período</span>
      </div>
      <ListaGestao estado={equipe} page={paginaEquipe} onPage={setPaginaEquipe} nome="Equipe de suporte">
        <div className="gestao-equipe">{equipe.dados?.content.map(t => {
          const percentualSla = t.comSla ? t.noPrazo * 100 / t.comSla : null;
          return <article className="gestao-tecnico" key={t.tecnicoId}>
            <div className="gestao-tecnico-topo"><div><h3>{t.nome}</h3>
              <span className={'gestao-situacao' + (t.ativo ? '' : ' gestao-situacao--inativa')}>{t.ativo ? 'Suporte ativo' : 'Acesso desativado'}</span></div>
            </div>
            <div className="gestao-resumo-nota">
              <Star size={25} aria-hidden="true" fill={t.media === null ? 'none' : 'currentColor'} />
              <strong>{t.media === null ? 'Sem nota' : t.media.toLocaleString('pt-BR', { maximumFractionDigits: 2 })}<small>{t.media !== null && ' / 5'}</small></strong>
              <span>{t.avaliacoes === 1 ? '1 avaliação recebida' : t.avaliacoes + ' avaliações recebidas'}</span>
            </div>
            <dl className="gestao-metricas">
              <div><dt>Chamados vinculados</dt><dd>{t.chamados}</dd></div>
              <div><dt>Concluídos</dt><dd>{t.concluidos}</dd></div>
              <div><dt>Em andamento</dt><dd>{t.ativos}</dd></div>
            </dl>
            <div className="gestao-sla">
              <div><span>Resoluções dentro do SLA</span><strong>{percentualSla === null ? 'Sem dados' : percentualSla.toLocaleString('pt-BR', { maximumFractionDigits: 1 }) + '%'}</strong></div>
              {percentualSla !== null && <meter min="0" max="100" value={percentualSla} aria-label={'Resoluções dentro do SLA de ' + t.nome} />}
            </div>
            <button className="secondary-button gestao-ver-avaliacoes" type="button" aria-label={'Ver avaliações de ' + t.nome} onClick={() => verAvaliacoes(t)}>
              Ver avaliações<ChevronRight size={16} aria-hidden="true" />
            </button>
          </article>;
        })}</div>
      </ListaGestao>
      <p className="gestao-nota-contexto"><Info size={16} aria-hidden="true" />A nota de um atendimento conta para cada técnico que participou. Técnicos sem avaliações ficam sem média.</p>
    </section> : <section className="gestao-conteudo" aria-labelledby="gestao-avaliacoes">
      <div className="gestao-cabecalho-secao"><div><h2 id="gestao-avaliacoes" tabIndex={-1}>{nomeTecnico ? 'Avaliações de ' + nomeTecnico : 'Avaliações dos clientes'}</h2>
        <p>Consulte as notas e os comentários deixados nos atendimentos.</p></div></div>
      <form className="gestao-filtros panel" onSubmit={e => e.preventDefault()} aria-label="Filtros de avaliações">
        <label>Nota<select value={filtros.nota} onChange={e => alterar('nota', e.target.value)}><option value="">Todas as notas</option>{[5, 4, 3, 2, 1].map(n => <option key={n} value={n}>{n} {n === 1 ? 'estrela' : 'estrelas'}</option>)}</select></label>
        <label>De<input type="date" value={filtros.inicio} max={filtros.fim || undefined} onChange={e => alterar('inicio', e.target.value)} /></label>
        <label>Até<input type="date" value={filtros.fim} min={filtros.inicio || undefined} onChange={e => alterar('fim', e.target.value)} /></label>
        <button className="secondary-button" type="button" onClick={limparFiltros}>Limpar filtros</button>
        {filtros.tecnicoId && <div className="gestao-filtro-ativo"><span>Técnico: <strong>{nomeTecnico}</strong></span>
          <button type="button" onClick={() => { alterar('tecnicoId', ''); setNomeTecnico(''); }}>Mostrar toda a equipe</button></div>}
      </form>
      <ListaGestao estado={avaliacoes} page={filtros.page} onPage={p => setFiltros(f => ({ ...f, page: p }))} nome="Avaliações">
        <div className="gestao-registros">{avaliacoes.dados?.content.map(a => <article className="gestao-avaliacao" key={a.chamadoId}>
          <div className="gestao-tecnico-topo"><div><Link className="gestao-protocolo" to={'/admin/chamados/' + encodeURIComponent(a.chamadoId)}>{a.protocolo}</Link><h3>{a.titulo}</h3></div>
            <span className="gestao-nota" aria-label={'Nota ' + a.nota + ' de 5'}><Star size={18} fill="currentColor" aria-hidden="true" />{a.nota} / 5</span></div>
          <p className={'gestao-comentario' + (!a.comentario ? ' gestao-comentario--vazio' : '')}>{a.comentario || 'O cliente não deixou um comentário.'}</p>
          <div className="gestao-metadados">
            <span><small>Cliente</small>{a.solicitante}</span>
            <span><small>Equipe do atendimento</small>{a.tecnicos.map(t => t.nome).join(', ') || 'Sem técnico atribuído'}</span>
            <span><small>Avaliado em</small><time dateTime={a.avaliadoEm}>{dataGestao(a.avaliadoEm)}</time></span>
          </div>
        </article>)}</div>
      </ListaGestao>
    </section>}
  </div>;
}
