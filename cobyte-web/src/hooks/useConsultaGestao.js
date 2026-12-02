import { useEffect, useState } from 'react';

export function useConsultaGestao(consultar, filtros) {
  const [estado, setEstado] = useState({ carregando: true, dados: null, erro: '' });
  const [revisao, setRevisao] = useState(0);
  // Chave estável para não repetir a consulta a cada render do formulário.
  const parametros = JSON.stringify(filtros);
  useEffect(() => {
    const controle = new AbortController();
    const timer = setTimeout(async () => {
      setEstado({ carregando: true, dados: null, erro: '' });
      try {
        const dados = await consultar(JSON.parse(parametros), controle.signal);
        if (!controle.signal.aborted) setEstado({ carregando: false, dados, erro: '' });
      } catch (erro) {
        if (!controle.signal.aborted) setEstado({ carregando: false, dados: null, erro: erro.message || 'Não foi possível carregar os registros.' });
      }
    }, 200);
    return () => { clearTimeout(timer); controle.abort(); };
  }, [consultar, parametros, revisao]);
  return { ...estado, tentar: () => setRevisao(r => r + 1) };
}
