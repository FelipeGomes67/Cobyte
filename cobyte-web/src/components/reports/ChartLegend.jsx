export default function ChartLegend({ visible, onToggle }) {
  return <div className="trend-legend" aria-label="Legenda do gráfico">
    <button
      type="button"
      className={`trend-legend-toggle ${visible.opened ? '' : 'is-hidden'}`}
      aria-pressed={visible.opened}
      onClick={() => onToggle('opened')}
    >
      <i className="trend-legend-opened" aria-hidden="true"/>Criados no mês
    </button>
    <button
      type="button"
      className={`trend-legend-toggle ${visible.resolved ? '' : 'is-hidden'}`}
      aria-pressed={visible.resolved}
      onClick={() => onToggle('resolved')}
    >
      <i className="trend-legend-resolved" aria-hidden="true"/>Resolvidos no mês
    </button>
    <button
      type="button"
      className={`trend-legend-toggle ${visible.pending ? '' : 'is-hidden'}`}
      aria-pressed={visible.pending}
      onClick={() => onToggle('pending')}
    >
      <i className="trend-legend-pending" aria-hidden="true"/>Pendentes ao fim do mês
    </button>
    <button type="button" className={visible.canceled ? 'trend-legend-toggle' : 'trend-legend-toggle is-hidden'}
      aria-pressed={visible.canceled} onClick={() => onToggle('canceled')}>
      <i className="trend-legend-canceled" aria-hidden="true" />Cancelados no mês
    </button>
  </div>;
}
