import { useRef, useState } from 'react';
import { adicionarEvidencias } from '../../utils/evidenciasResolucao';
import '../../css/SeletorEvidencias.css';

export default function SeletorEvidencias({ arquivos, onAlterar, onErro, desabilitado = false, bytesExtras = 0,
  maxArquivos = Infinity, titulo = 'Anexos e evidências' }) {
  const camera = useRef(null), galeria = useRef(null), arquivo = useRef(null);
  const [arrastando, setArrastando] = useState(false);
  function adicionar(novos) {
    if (desabilitado || !novos.length) return;
    try { onAlterar(adicionarEvidencias(arquivos, novos, bytesExtras, maxArquivos)); onErro(''); }
    catch (erro) { onErro(erro.message); }
  }
  function selecionar(e) { adicionar(Array.from(e.target.files || [])); e.target.value = ''; }
  return <section className="seletor-evidencias" aria-label={titulo}>
    <h3 className="titulo-anexos">{titulo} <span aria-hidden="true">*</span></h3>
    <p className="subtexto-instrucao">Envie pelo menos uma imagem ou documento. Limite de 10 MB no total.</p>
    <input type="file" ref={camera} accept="image/png,image/jpeg,image/webp" capture="environment" onChange={selecionar} disabled={desabilitado} hidden />
    <input type="file" ref={galeria} accept="image/png,image/jpeg,image/webp" multiple onChange={selecionar} disabled={desabilitado} hidden />
    <input type="file" ref={arquivo} accept=".png,.jpg,.jpeg,.webp,.pdf" multiple onChange={selecionar} disabled={desabilitado} hidden />
    <div className={`dropzone-box ${arrastando ? 'arrastando' : ''} ${desabilitado ? 'desabilitado' : ''}`}
      onDragOver={e => { e.preventDefault(); if (!desabilitado) setArrastando(true); }} onDragLeave={() => setArrastando(false)}
      onDrop={e => { e.preventDefault(); setArrastando(false); adicionar(Array.from(e.dataTransfer?.files || [])); }}>
      <p className="dropzone-texto">{arrastando ? 'Solte os arquivos aqui...' : 'Arraste e solte os seus arquivos aqui'}</p>
      <div className="botoes-upload-grupo">
        <button type="button" className="btn-upload-opcao" onClick={() => camera.current?.click()} disabled={desabilitado}><img src="/icons/Camera.svg" alt="" /> Tirar foto</button>
        <button type="button" className="btn-upload-opcao" onClick={() => galeria.current?.click()} disabled={desabilitado}><img src="/icons/Galeria.svg" alt="" /> Galeria</button>
        <button type="button" className="btn-upload-opcao" onClick={() => arquivo.current?.click()} disabled={desabilitado}><img src="/icons/icone_clips.svg" alt="" /> Procurar arquivo</button>
      </div>
      <span className="dica-formatos">PNG, JPG, WEBP ou PDF · até 10 MB no total{Number.isFinite(maxArquivos) ? ` · até ${maxArquivos} arquivos` : ''}</span>
    </div>
    {arquivos.length > 0 && <ul className="lista-anexos-carregados">{arquivos.map((f, i) => <li key={i} className="card-anexo-item">
      <div className="icone-anexo-box"><img src="/icons/file.svg" alt="" /></div>
      <div className="info-anexo"><strong title={f.name}>{f.name}</strong><small>{Math.max(1, Math.ceil(f.size / 1024))} KB</small></div>
      <button type="button" className="btn-remover-anexo" disabled={desabilitado} aria-label={'Remover ' + f.name}
        onClick={() => onAlterar(arquivos.filter((_, indice) => indice !== i))}>×</button>
    </li>)}</ul>}
  </section>;
}
