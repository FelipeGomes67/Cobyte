import { useCallback, useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { CheckCircle2, Info, X } from 'lucide-react';
import { ContextoToast } from '../../context/toastContext';
import '../../css/FeedbackCriacaoChamado.css';

function Toast({ aviso, aoFechar }) {
  const [pausado, setPausado] = useState(false);
  const [saindo, setSaindo] = useState(false);
  useEffect(() => {
    if (pausado || saindo) return;
    const tempo = setTimeout(() => setSaindo(true), 8000);
    return () => clearTimeout(tempo);
  }, [pausado, saindo]);
  useEffect(() => {
    if (!saindo) return;
    const reduzirMovimento = globalThis.matchMedia?.('(prefers-reduced-motion: reduce)')?.matches;
    const tempo = setTimeout(aoFechar, reduzirMovimento ? 0 : 180);
    return () => clearTimeout(tempo);
  }, [saindo, aoFechar]);
  const Icone = aviso.tipo === 'aviso' ? Info : CheckCircle2;
  return createPortal(<div className={'toast-criacao toast-criacao--' + aviso.tipo + (saindo ? ' toast-criacao--saindo' : '')}
    inert={saindo}
    onMouseEnter={() => setPausado(true)} onMouseLeave={() => setPausado(false)}
    onFocus={() => setPausado(true)} onBlur={evento => { if (!evento.currentTarget.contains(evento.relatedTarget)) setPausado(false); }}>
    <Icone className="toast-criacao-icone" size={24} aria-hidden="true" />
    <div role="status" aria-live="polite" aria-atomic="true"><strong>{aviso.titulo}</strong><p>{aviso.mensagem}</p></div>
    <button type="button" onClick={() => setSaindo(true)} aria-label="Fechar confirmação"><X size={18} aria-hidden="true" /></button>
  </div>, document.body);
}

export default function ProvedorToast({ children }) {
  const [aviso, setAviso] = useState(null);
  const sequencia = useRef(0);
  const notificar = useCallback(dados => {
    setAviso({ ...dados, tipo: dados.tipo === 'aviso' ? 'aviso' : 'sucesso', id: ++sequencia.current });
  }, []);
  const fechar = useCallback(() => setAviso(null), []);
  return <ContextoToast.Provider value={notificar}>
    {children}
    {aviso && <Toast key={aviso.id} aviso={aviso} aoFechar={fechar} />}
  </ContextoToast.Provider>;
}
