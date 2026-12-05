import { formatChartNumber } from '../../utils/chartUtils';

export default function ChartSummary({ totals }) {
  const pending = totals.pending == null ? 'Sem histórico suficiente' : formatChartNumber(totals.pending);
  return <div className="trend-annual-summary" aria-label="Resumo do ano e saldo do último mês disponível">
    <span className="trend-summary-opened"><i/> <strong>{formatChartNumber(totals.opened)}</strong> criados no ano</span>
    <span className="trend-summary-resolved"><i/> <strong>{formatChartNumber(totals.resolved)}</strong> resolvidos no ano</span>
    <span className="trend-summary-canceled"><i/> <strong>{formatChartNumber(totals.canceled)}</strong> cancelados no ano</span>
    <span className="trend-summary-pending"><i/> <strong>{pending}</strong> pendentes no último mês disponível</span>
  </div>;
}
