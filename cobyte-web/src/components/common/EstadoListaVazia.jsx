import { Inbox, SearchX } from 'lucide-react';
import '../../css/EstadoListaVazia.css';

export default function EstadoListaVazia({ filtrado = false, titulo, mensagem, onLimpar, rotuloLimpar = 'Limpar busca e filtros', onPrimeiraPagina }) {
  const Icone = filtrado ? SearchX : Inbox;
  return <div className="estado-lista-vazia" role="status" aria-live="polite">
    <Icone size={28} strokeWidth={1.6} aria-hidden="true" />
    <h3>{titulo || (filtrado ? 'Nenhum resultado para os filtros' : 'Nenhum registro disponível')}</h3>
    <p>{mensagem || (filtrado
      ? 'Altere a busca ou limpe os filtros para consultar outros registros.'
      : 'Os registros aparecerão aqui quando estiverem disponíveis.')}</p>
    {filtrado && onLimpar && <button type="button" className="secondary-button" onClick={onLimpar}>{rotuloLimpar}</button>}
    {onPrimeiraPagina && <button type="button" className="secondary-button" onClick={onPrimeiraPagina}>Voltar à primeira página</button>}
  </div>;
}
