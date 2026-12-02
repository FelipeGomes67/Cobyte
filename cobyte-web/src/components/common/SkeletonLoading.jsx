import '../../css/SkeletonLoading.css';

function Bloco({ classe = '' }) {
  return <span className={'skeleton-bloco ' + classe} />;
}

function Linhas({ quantidade = 5 }) {
  return Array.from({ length: quantidade }, (_, i) => <div className="skeleton-linha" key={i}>
    <Bloco classe="skeleton-avatar" /><div className="skeleton-textos"><Bloco /><Bloco classe="skeleton-curto" /></div>
    <Bloco classe="skeleton-badge" />
  </div>);
}

export default function SkeletonLoading({ variante = 'lista', mensagem = 'Carregando conteúdo...' }) {
  return <div className={'skeleton-loading skeleton-loading--' + variante} role="status" aria-live="polite" aria-busy="true">
    <span className="skeleton-sr-only">{mensagem}</span>
    <div aria-hidden="true" className="skeleton-visual">
      {variante === 'dashboard' || variante === 'pagina' ? <>
        <div className="skeleton-metricas">{[0, 1, 2, 3].map(i => <div className="skeleton-painel" key={i}>
          <Bloco classe="skeleton-curto" /><Bloco classe="skeleton-numero" /><Bloco />
        </div>)}</div>
        <div className="skeleton-graficos">{[0, 1, 2].map(i => <div className="skeleton-painel" key={i}>
          <Bloco classe="skeleton-titulo" /><Bloco classe="skeleton-grafico" />
        </div>)}</div>
      </> : variante === 'detalhes' ? <div className="skeleton-detalhes">
        <div className="skeleton-painel"><Bloco classe="skeleton-titulo" /><Bloco /><Bloco classe="skeleton-curto" /><Bloco classe="skeleton-grafico" /><Linhas quantidade={3} /></div>
        <div className="skeleton-painel"><Bloco classe="skeleton-titulo" /><Linhas quantidade={4} /></div>
      </div> : variante === 'formulario' ? <div className="skeleton-painel">
        <Bloco classe="skeleton-titulo" /><div className="skeleton-campos">{[0, 1, 2, 3].map(i => <Bloco classe="skeleton-campo" key={i} />)}</div>
        <Bloco classe="skeleton-grafico" />
      </div> : <div className="skeleton-painel"><Linhas quantidade={variante === 'compacto' ? 3 : 5} /></div>}
    </div>
  </div>;
}
