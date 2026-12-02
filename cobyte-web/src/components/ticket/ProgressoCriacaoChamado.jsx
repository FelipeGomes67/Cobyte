import { useId } from 'react';
import { createPortal } from 'react-dom';
import { LoaderCircle } from 'lucide-react';
import { useFocusTrap } from '../../hooks/useFocusTrap';
import '../../css/FeedbackCriacaoChamado.css';

export default function ProgressoCriacaoChamado({ aberto }) {
  const foco = useFocusTrap(aberto);
  const titulo = useId();
  const descricao = useId();
  if (!aberto) return null;
  return createPortal(<div className="criacao-chamado-backdrop">
    <section ref={foco} className="criacao-chamado-modal" role="dialog" aria-modal="true"
      aria-labelledby={titulo} aria-describedby={descricao} tabIndex={-1}>
      <span className="criacao-chamado-icone"><LoaderCircle size={32} aria-hidden="true" /></span>
      <h2 id={titulo}>Registrando seu chamado</h2>
      <p id={descricao}>Estamos enviando suas evidências e analisando o relato para registrar o atendimento.</p>
      <p className="criacao-chamado-espera" role="status">Isso pode levar alguns instantes. Aguarde a confirmação.</p>
    </section>
  </div>, document.body);
}
