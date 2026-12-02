import { useState } from 'react';
import { useConsultaGestao } from '../../hooks/useConsultaGestao';
import { listarResolucoesChamado } from '../../services/ticketService';
import EstadoConteudo from '../common/EstadoConteudo';
import '../../css/ResolucaoChamado.css';

const consultar = ({ chamadoId, page }, signal) => listarResolucoesChamado(chamadoId, page, signal);

export default function SecaoResolucoes({ chamadoId, revisao, renderAnexos }) {
  const [page, setPage] = useState(0);
  const estado = useConsultaGestao(consultar, { chamadoId, page, revisao });
  return <section className="resolucoes-secao" aria-label="Evidências de resolução" aria-busy={estado.carregando}>
    <h3>Evidências de resolução</h3>
    {estado.carregando ? <EstadoConteudo tipo="carregando" variante="compacto" mensagem="Carregando evidências de resolução..." />
      : estado.erro ? <EstadoConteudo tipo="erro" mensagem={estado.erro} onTentar={estado.tentar} />
      : estado.dados.content.length ? <>
        {estado.dados.content.map(r => <article className="resolucao-registro" key={r.id}>
          <header><strong>{r.tecnicoNome}</strong><time dateTime={r.registradoEm}>{new Date(r.registradoEm).toLocaleString('pt-BR')}</time></header>
          <p>{r.descricao}</p>{renderAnexos(r.anexos)}
        </article>)}
        {estado.dados.totalPages > 1 && <nav className="resolucao-acoes" aria-label="Paginação de resoluções">
          <button type="button" className="secondary-button" disabled={!page} onClick={() => setPage(p => p - 1)}>Anteriores</button>
          <span>Página {page + 1} de {estado.dados.totalPages}</span>
          <button type="button" className="secondary-button" disabled={page + 1 >= estado.dados.totalPages} onClick={() => setPage(p => p + 1)}>Próximas</button>
        </nav>}
      </> : <p className="resolucao-vazia">Nenhuma evidência de resolução registrada. Chamados antigos podem ter sido concluídos antes desta exigência.</p>}
  </section>;
}
