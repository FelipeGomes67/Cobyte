import { useCallback } from 'react';
import { useDadosChamados } from './useDadosChamados';
import { mapearChamadoApi } from '../services/ticketService';
import api from '../services/api';

// Projeção para gráficos legados: não baixa descrições, resumo da IA ou evidências.
export function useTickets(escopo = 'pessoal', tentativa = 0) {
  const buscar = useCallback(async () => {
    const { data } = await api.get('/chamados/resumo-listagem', { params: { escopo } });
    if (!Array.isArray(data)) throw new Error('Resposta de indicadores inválida.');
    return data.map(mapearChamadoApi);
  }, [escopo]);
  const estado = useDadosChamados('resumo:' + escopo, buscar, tentativa);
  return { ...estado, tickets: estado.data || [] };
}
