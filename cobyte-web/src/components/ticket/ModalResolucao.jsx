import { useEffect, useRef, useState } from 'react';
import FormModal from '../common/FormModal';
import SeletorEvidencias from './SeletorEvidencias';
import { resolverChamado } from '../../services/ticketService';
import { validarResolucao } from '../../utils/evidenciasResolucao';
import '../../css/ResolucaoChamado.css';

export default function ModalResolucao({ chamadoId, onFechar, onSalvo }) {
  const [descricao, setDescricao] = useState('');
  const [arquivos, setArquivos] = useState([]);
  const [erro, setErro] = useState('');
  const [salvando, setSalvando] = useState(false);
  const emCurso = useRef(false);
  const montado = useRef(true);
  useEffect(() => { montado.current = true; return () => { montado.current = false; }; }, []);
  // O formulário é montado por chamado; a resposta de uma página antiga não altera a nova.
  const fechar = () => { if (!emCurso.current) onFechar(); };
  async function salvar(evento) {
    evento.preventDefault();
    if (emCurso.current) return;
    try { validarResolucao(descricao, arquivos); }
    catch (falha) { setErro(falha.message); return; }
    emCurso.current = true; setSalvando(true); setErro('');
    try {
      const atualizado = await resolverChamado(chamadoId, descricao, arquivos);
      if (montado.current) onSalvo(atualizado);
    } catch (falha) { if (montado.current) setErro(falha.message || 'Não foi possível registrar a resolução. Seus dados foram mantidos.'); }
    finally { emCurso.current = false; if (montado.current) setSalvando(false); }
  }
  return <FormModal open title="Comprovar resolução do chamado" busy={salvando} onClose={fechar}>
    <form className="resolucao-form" onSubmit={salvar}>
      <p>Descreva o que foi feito e anexe a comprovação. O chamado só será marcado como resolvido após salvar ambos.</p>
      <label><span className="resolucao-label-texto">Descrição da solução <span aria-hidden="true">*</span></span>
        <textarea required minLength={10} maxLength={4000} rows={5} disabled={salvando} value={descricao}
          onChange={e => setDescricao(e.target.value)} placeholder="Explique a solução aplicada e como o funcionamento foi verificado." />
        <small>{descricao.trim().length}/4000 caracteres · mínimo de 10</small>
      </label>
      <SeletorEvidencias titulo="Arquivos da resolução" arquivos={arquivos} onAlterar={setArquivos} onErro={setErro}
        desabilitado={salvando} maxArquivos={10} />
      {erro && <p className="resolucao-erro" role="alert">{erro}</p>}
      {salvando && <p role="status">Salvando a evidência e registrando a resolução...</p>}
      <div className="resolucao-acoes"><button className="secondary-button" type="button" disabled={salvando} onClick={fechar}>Voltar</button>
        <button className="primary-button" disabled={salvando || descricao.trim().length < 10 || !arquivos.length}>{salvando ? 'Registrando...' : 'Salvar evidência e resolver'}</button></div>
    </form>
  </FormModal>;
}
