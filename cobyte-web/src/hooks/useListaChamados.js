import { useCallback, useEffect, useId, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useDadosChamados } from './useDadosChamados';
import api from '../services/api';
import { mapearChamadoApi, formatarNomeStatus, formatarNomePrioridade } from '../services/ticketService';
import { parametrosListagem } from '../utils/consultaChamados';

export function useListaChamados(visao, tentativa = 0) {
  const entrada = useId();
  const [url] = useSearchParams();
  const consulta = JSON.stringify(parametrosListagem(url, visao));
  const [adiada, setAdiada] = useState(consulta);
  useEffect(() => {
    const t = setTimeout(() => setAdiada(consulta), 250);
    return () => clearTimeout(t);
  }, [consulta]);
  const buscar = useCallback(async () => {
    const { data } = await api.get('/chamados/listagem', { params: JSON.parse(adiada) });
    if (!Array.isArray(data?.pagina?.content) || !Number.isFinite(data.pagina.totalElements)
      || !data.status || !data.prioridades || !Array.isArray(data.responsaveis)) throw new Error('Resposta da listagem inválida.');
    return { tickets: data.pagina.content.map(mapearChamadoApi),
      remoto: { ...data.pagina,
        status: Object.fromEntries(Object.entries(data.status).map(([k,v]) => [formatarNomeStatus(k),v])),
        prioridades: Object.fromEntries(Object.entries(data.prioridades).map(([k,v]) => [k === 'CANCELADO' ? 'Cancelado' : formatarNomePrioridade(k === 'A_DEFINIR' ? null : k),v])),
        responsaveis: [...data.responsaveis.map(t => ({ valor: 'id:' + t.id, nome: t.nome })), { valor: 'sem-responsavel', nome: 'Sem responsável' }],
      } };
  }, [adiada]);
  const estado = useDadosChamados('lista:' + entrada + ':' + adiada, buscar, tentativa);
  // A consulta anterior não deve aparecer durante o debounce dos filtros.
  const aguardandoConsulta = consulta !== adiada;
  const data = aguardandoConsulta ? null : estado.data;
  return { ...estado, data, loading: aguardandoConsulta || estado.loading,
    error: aguardandoConsulta ? null : estado.error,
    tickets: data?.tickets || [], remoto: data?.remoto, atualizando: aguardandoConsulta };
}
