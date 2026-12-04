import { useCallback, useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { Link } from 'react-router-dom';
import { CheckCircle2, Info, X } from 'lucide-react';
import { ContextoToast } from '../../context/toastContext';
import '../../css/FeedbackCriacaoChamado.css';

function Toast({ aviso, aoFechar }) {
  const [mouseSobre, setMouseSobre] = useState(false);
  const [comFoco, setComFoco] = useState(false);
  const pausado = mouseSobre || comFoco;
  const restante = useRef(8000);
  const [saindo, setSaindo] = useState(false);
  useEffect(() => {
    if (pausado || saindo) return;
    const inicio = performance.now();
    const tempo = setTimeout(() => setSaindo(true), restante.current);
    return () => {
      clearTimeout(tempo);
      restante.current = Math.max(0, restante.current - (performance.now() - inicio));
    };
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
    onMouseEnter={() => setMouseSobre(true)} onMouseLeave={() => setMouseSobre(false)}
    onFocus={() => setComFoco(true)} onBlur={evento => { if (!evento.currentTarget.contains(evento.relatedTarget)) setComFoco(false); }}>
    <Icone className="toast-criacao-icone" size={24} aria-hidden="true" />
    <div role="status" aria-live="polite" aria-atomic="true"><strong>{aviso.titulo}</strong><p>{aviso.mensagem}</p>{aviso.destino && <Link to={aviso.destino} onClick={aoFechar}>{aviso.textoAcao || 'Ver chamado'}</Link>}</div>
    <button type="button" onClick={() => setSaindo(true)} aria-label="Fechar confirmação"><X size={18} aria-hidden="true" /></button>
    <span className="toast-criacao-tempo" aria-hidden="true"><span style={{ animationPlayState: pausado || saindo ? 'paused' : 'running' }} /></span>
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
