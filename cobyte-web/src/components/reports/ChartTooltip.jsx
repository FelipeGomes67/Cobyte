import { formatChartNumber } from '../../utils/chartUtils';

export default function ChartTooltip({ month, year, opened, resolved, pending, canceled, left, top, above, arrowLeft }) {
  if (!month) return null;

  return <div
    className={`trend-tooltip ${above ? 'trend-tooltip--above' : 'trend-tooltip--below'}`}
    style={{ left, top, '--tooltip-arrow-left': arrowLeft }}
    role="status"
    aria-live="polite"
  >
    <strong>{month} {year}</strong>
    <span className="opened-value">Criados no mês: {formatChartNumber(opened)}</span>
    <span className="resolved-value">Resolvidos no mês: {formatChartNumber(resolved)}</span>
    <span className="pending-value">Pendentes ao fim do mês: {pending == null ? 'Sem histórico suficiente' : formatChartNumber(pending)}</span>
    <span className="canceled-value">Cancelados no mês: {formatChartNumber(canceled)}</span>
    <small>No mês atual, pendentes representa o saldo até agora.</small>
  </div>;
}
