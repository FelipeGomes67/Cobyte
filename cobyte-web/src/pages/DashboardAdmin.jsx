import { useCallback, useState } from 'react';
import { Link } from 'react-router-dom';
import { Ticket, Activity, CircleCheck, Clock3, Star, TriangleAlert, Trophy, Users, ArrowRight } from 'lucide-react';
import { useAutenticacao } from '../hooks/useAuth';
import { useDadosChamados } from '../hooks/useDadosChamados';
import api from '../services/api';
import '../css/DashboardAdmin.css';

const numero = valor => Number(valor || 0).toLocaleString('pt-BR');
const nota = valor => valor == null ? 'Sem avaliações' : Number(valor).toLocaleString('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });
function Ranking({ titulo, descricao, itens, tipo, Icone }) {
  const maior = Math.max(1, ...itens.map(i => tipo === 'nota' ? i.media : tipo === 'resolvidos' ? i.resolvidos : i.chamados));
  return <section className={'gestao-ranking gestao-ranking-' + tipo} aria-label={titulo}>
    <header><span className="gestao-ranking-icone"><Icone size={22} aria-hidden="true" /></span><div><h2>{titulo}</h2><p>{descricao}</p></div></header>
    {itens.length ? <ol>{itens.map((item, indice) => {
      const valor = tipo === 'nota' ? item.media : tipo === 'resolvidos' ? item.resolvidos : item.chamados;
      return <li key={item.id}>
        <span className="gestao-posicao" aria-label={'Posição ' + (indice + 1)}>{indice + 1}</span>
        <div className="gestao-ranking-pessoa"><div><strong>{item.nome}</strong><b>{tipo === 'nota' ? '★ ' + nota(valor) : numero(valor)}</b></div>
          <span className="gestao-barra" aria-hidden="true"><i style={{ width: (100 * valor / maior) + '%' }} /></span>
          <small>{tipo === 'nota' ? numero(item.avaliacoes) + (item.avaliacoes === 1 ? ' avaliação recebida' : ' avaliações recebidas') : tipo === 'resolvidos' ? 'Resolvidos ou fechados · ' + numero(item.ativos) + ' ativos' : 'Chamados abertos no período'}</small>
        </div>
      </li>;
    })}</ol> : <div className="gestao-ranking-vazio">Ainda não há {tipo === 'nota' ? 'avaliações recebidas' : tipo === 'resolvidos' ? 'atendimentos concluídos' : 'solicitações'} neste período.</div>}
  </section>;
}
export default function DashboardAdmin() {
  const { usuario } = useAutenticacao();
  const [dias, setDias] = useState('30');
  const [tentativa, setTentativa] = useState(0);
  const buscar = useCallback(async () => {
    const { data } = await api.get('/admin/dashboard', { params: { dias } });
    if (!Number.isFinite(data?.total) || !['melhoresNotas','maisResolvidos','maisSolicitam'].every(k => Array.isArray(data[k]))) throw new Error('Resposta do dashboard inválida.');
    return data;
  }, [dias]);
  const { data, loading, error } = useDadosChamados('gestao:' + dias, buscar, tentativa);
  const cards = [
    ['Total de chamados', data?.total, Ticket, 'azul'],
    ['Em andamento', data?.ativos, Activity, 'ciano'],
    ['Resolvidos e fechados', data?.concluidos, CircleCheck, 'verde'],
    ['Aguardando solicitante', data?.aguardando, Clock3, 'laranja'],
    ['Ativos com SLA vencido', data?.vencidos, TriangleAlert, 'vermelho'],
    ['Nota média da equipe', data?.media == null ? '—' : nota(data.media) + ' / 5', Star, 'ouro'],
  ];
  return <div className="dashboard-gestao">
    <div className="page-heading"><div><div className="eyebrow">{usuario?.empresaNome || 'Sua empresa'}</div><h1>Dashboard de gestão</h1><p>Visão dos atendimentos, da equipe e das solicitações da sua empresa.</p></div>
      <label className="gestao-periodo">Chamados abertos<select value={dias} onChange={e => setDias(e.target.value)}>
        <option value="7">Nos últimos 7 dias</option><option value="30">Nos últimos 30 dias</option><option value="90">Nos últimos 90 dias</option><option value="0">Em todo o período</option>
      </select></label>
    </div>
    {error && <div className="data-warning" role="alert">{error} <button type="button" onClick={() => setTentativa(v => v + 1)}>Tentar novamente</button></div>}
    <div className="gestao-indicadores" aria-busy={loading}>{cards.map(([titulo, valor, Icone, cor]) => <article className={'gestao-indicador gestao-cor-' + cor} key={titulo}>
      <span className="gestao-indicador-icone"><Icone size={23} aria-hidden="true" /></span>
      <div><h2>{titulo}</h2><strong>{loading ? <span className="gestao-skeleton" aria-label="Carregando" /> : typeof valor === 'number' ? numero(valor) : valor ?? '—'}</strong>
        {titulo === 'Nota média da equipe' && !loading && <small>{numero(data?.avaliacoes)} avaliações recebidas</small>}
      </div>
    </article>)}</div>
    <p className="gestao-contexto">Indicadores baseados na abertura dos chamados no período selecionado e na situação atual. Cancelados: {loading ? '…' : numero(data?.cancelados)}. As médias consideram somente chamados avaliados.</p>
    {loading ? <div className="gestao-rankings" aria-label="Carregando rankings">{[1,2,3].map(i => <div key={i} className="gestao-ranking gestao-ranking-carregando"><span className="gestao-skeleton" /></div>)}</div> :
      data && <div className="gestao-rankings">
        <Ranking titulo="Suportes com melhor avaliação" descricao="Média de notas recebidas, de 1 a 5." itens={data.melhoresNotas} tipo="nota" Icone={Star} />
        <Ranking titulo="Suportes com mais resoluções" descricao="Atendimentos resolvidos ou fechados." itens={data.maisResolvidos} tipo="resolvidos" Icone={Trophy} />
        <Ranking titulo="Clientes com mais solicitações" descricao="Quem mais abriu chamados no período." itens={data.maisSolicitam} tipo="clientes" Icone={Users} />
      </div>}
    <div className="gestao-rodape"><p>Um chamado com vários técnicos conta uma vez para cada participante. Os totais da empresa contam cada chamado uma única vez.</p>
      <Link to="/admin/qualidade">Ver qualidade do atendimento <ArrowRight size={17} aria-hidden="true" /></Link>
    </div>
  </div>;
}
