import { useAutenticacao } from '../hooks/useAuth';
import { prepararRelatorio, baixarCsvRelatorio } from '../utils/exportacaoRelatorios';
import AvisoCarregamentoDados from '../components/common/AvisoCarregamentoDados';
import { formatChartNumber } from '../utils/chartUtils';
import { BarrasResumo } from "../components/reports/ResumoEmpresa";
import { useState } from "react";
import { Check, Clock3, Star } from "lucide-react";
import { useTickets } from "../hooks/useTickets";
import { correspondeTecnico, opcoesTecnicos } from '../utils/filtroTecnicos';
import EvolucaoMensalChart from "../components/reports/EvolucaoMensalChart";
import {
  getAxisScale,
  getMonthlyTrend,
  getReportSummary,
  getReportYears,
} from "../utils/reportMetrics";

function PageHeading({ carregando }) {
  return (
    <div className="page-heading reports-heading">
      <div>
        <h1>Relatórios</h1>
        <p>Indicadores de desempenho do atendimento.</p><AvisoCarregamentoDados carregando={carregando} />
      </div>
    </div>
  );
}

function MetricCard({ icon, value, label, tone, suffix = "" }) {
  return (
    <article className={`metric-card ${tone}`}>
      <span className="metric-icon">{icon}</span>
      <strong>{value === null ? "Sem dados" : `${value}${suffix}`}</strong>
      <span>{label}</span>
    </article>
  );
}

// As larguras e o eixo usam o mesmo axisMax, então valor, barra e escala sempre coincidem.
function HorizontalBars({ items, variant = "category" }) {
  const [tooltip, setTooltip] = useState(null);
  const { axisMax, ticks } = getAxisScale(
    Math.max(0, ...items.map((item) => item.count)),
  );
  return (
    <>
      <div
        className={`bar-chart ${variant === "priority" ? "priority-bar-chart" : ""}`}
      >
        {items.map((item, index) => (
          <div
            className={`bar-row ${variant === "priority" ? "priority-bar-row" : ""}`}
            key={item.name}
            tabIndex="0"
            aria-label={`${item.name}: ${item.count} ${item.count === 1 ? "chamado" : "chamados"}`}
            onFocus={() => setTooltip(item.name)}
            onBlur={() => setTooltip(null)}
            onMouseEnter={() => setTooltip(item.name)}
            onMouseLeave={() => setTooltip(null)}
          >
            <span
              className={
                variant === "priority" ? "priority-bar-label" : undefined
              }
            >
              {variant === "priority" && (
                <i aria-hidden="true" style={{ backgroundColor: item.color }} />
              )}
              {item.name}
            </span>
            <i className="bar-track">
              <b
                style={{
                  width: `${(item.count / axisMax) * 100}%`,
                  ...(item.color ? { backgroundColor: item.color } : {}),
                  "--bar-index": index,
                }}
              />
              {tooltip === item.name && (
                <em className="bar-tooltip">
                  {item.count} {item.count === 1 ? "chamado" : "chamados"}
                </em>
              )}
            </i>
            <small style={{ textAlign: "center" }}>{item.count}</small>
          </div>
        ))}
      </div>
      <div
        className={`axis ${variant === "priority" ? "priority-axis" : ""}`}
        aria-hidden="true"
      >
        {ticks.map((tick) => (
          <span key={tick} style={{ left: `${(tick / axisMax) * 100}%` }}>
            {tick.toLocaleString("pt-BR")}
          </span>
        ))}
      </div>
    </>
  );
}
function CategoryChart({ categories, carregando }) {
  return (
    <section className="panel chart-panel category-panel">
      <h2>Chamados por Categoria</h2>
      {!carregando && categories.every((item) => item.count === 0) ? (
        <div className="chart-empty">Sem dados no período</div>
      ) : (
        <div className="category-chart-content">
          <HorizontalBars items={categories} />
        </div>
      )}
    </section>
  );
}

function PriorityChart({ priorities, carregando }) {
  return (
    <section className="panel chart-panel priority-panel">
      <div className="priority-panel-heading">
        <div>
          <h2>Chamados por Prioridade</h2>
          <p>Distribuição por nível de atendimento</p>
        </div>
        <span>{priorities.length} níveis</span>
      </div>
      {!carregando && priorities.every((item) => item.count === 0) ? (
        <div className="chart-empty">Sem dados no período</div>
      ) : (
        <HorizontalBars items={priorities} variant="priority" />
      )}
    </section>
  );
}

function getPeakMonth(months, key) {
  return months.reduce((peak, item) => {
    const value = Number.isFinite(item[key]) ? Math.max(0, item[key]) : 0;
    return !peak || value > peak.value ? { month: item.month, value } : peak;
  }, null);
}

function MonthlyHighlights({ trend, year }) {
  const months = trend.filter(item => item.available);
  if (!months.length) return null;

  const highlights = [
    { key: 'opened', label: 'Mais chamados criados', verb: 'criado' },
    { key: 'resolved', label: 'Mais chamados resolvidos', verb: 'resolvido' },
  ].map(item => ({ ...item, peak: getPeakMonth(months, item.key) }));

  return <section className="panel report-highlights" aria-labelledby="report-highlights-title">
    <div className="report-highlights-heading">
      <h2 id="report-highlights-title">Destaques do período</h2>
      <span>{year}</span>
    </div>
    <div className="report-highlights-grid">
      {highlights.map(({ key, label, verb, peak }) => (
        <article className={`report-highlight report-highlight-${key}`} key={key}>
          <span>{label}</span>
          <strong>{peak.value > 0 ? `${peak.month}.` : 'Sem registros'}</strong>
          <small>{peak.value > 0
            ? `${formatChartNumber(peak.value)} ${peak.value === 1 ? `chamado ${verb}` : `chamados ${verb}s`}`
            : `Nenhum chamado ${verb} no período`}</small>
        </article>
      ))}
    </div>
  </section>;
}

export default function ReportsPage() {
  const { usuario } = useAutenticacao();
  const [exportando, setExportando] = useState(false);
  const [erroExportacao, setErroExportacao] = useState('');
  const { tickets: todos, loading, error } = useTickets();
  const [tecnico, setTecnico] = useState("");
  const [inicio, setInicio] = useState("");
  const [fim, setFim] = useState("");
  const tecnicos = opcoesTecnicos(todos);
  const tickets = todos.filter(
    (t) =>
      correspondeTecnico(t, tecnico) &&
      (!inicio || t.createdAt?.slice(0, 10) >= inicio) &&
      (!fim || t.createdAt?.slice(0, 10) <= fim),
  );
  const agrupar = (campo) =>
    Object.entries(
      tickets.reduce((acc, t) => {
        const nome = campo === "origem"
          ? ["VOZ", "AUDIO_VOZ"].includes(t.origem) ? "Voz" : t.origem ? "Texto" : "Não informado"
          : t[campo] || "Não informado";
        acc[nome] = (acc[nome] || 0) + 1;
        return acc;
      }, {}),
    )
      .map(([nome, quantidade]) => ({ nome, quantidade }))
      .sort(
        (a, b) =>
          b.quantidade - a.quantidade || a.nome.localeCompare(b.nome, "pt-BR"),
      );
  const years = getReportYears();
  const [selectedYear, setSelectedYear] = useState(() => years[0]);
  async function exportar(formato) {
    if (loading || exportando || error) return;
    setExportando(true); setErroExportacao('');
    try {
      const r = prepararRelatorio({ tickets, empresa: usuario?.empresaNome || usuario?.empresa,
        inicio, fim, tecnico: tecnicos.find(t => t.valor === tecnico)?.nome || 'Todos', ano: selectedYear });
      if (formato === 'csv') baixarCsvRelatorio(r);
      else { const { baixarPdfRelatorio } = await import('../utils/exportacaoPdf'); baixarPdfRelatorio(r); }
    } catch (erro) { setErroExportacao(erro.message || 'Não foi possível exportar. Tente novamente.'); }
    finally { setExportando(false); }
  }
  const summary = getReportSummary(tickets);
  if (loading && !tickets.length) { summary.rating = 0; summary.firstResponseMinutes = 0; summary.slaPercent = 0; }
  const trend = getMonthlyTrend(tickets, new Date(), selectedYear);
  const rating =
    summary.rating === null
      ? null
      : summary.rating.toLocaleString("pt-BR", { maximumFractionDigits: 1 });
  const firstResponse =
    summary.firstResponseMinutes === null
      ? null
      : Math.round(summary.firstResponseMinutes);
  return (
    <>
      <PageHeading carregando={loading} />
      <div className="panel relatorio-filtros">
        <label>
          Técnico responsável
          <select value={tecnico} onChange={(e) => setTecnico(e.target.value)}>
            <option value="">Todos</option>
            {tecnicos.map((n) => (
              <option key={n.valor} value={n.valor}>{n.nome}</option>
            ))}
          </select>
        </label>
        <label>
          Abertos a partir de
          <input
            type="date"
            value={inicio}
            max={fim || undefined}
            onChange={(e) => setInicio(e.target.value)}
          />
        </label>
        <label>
          Abertos até
          <input
            type="date"
            value={fim}
            min={inicio || undefined}
            onChange={(e) => setFim(e.target.value)}
          />
        </label>
        <button
          type="button"
          className="secondary-button relatorio-limpar-filtros"
          onClick={() => {
            setTecnico("");
            setInicio("");
            setFim("");
          }}
        >
          Limpar filtros
        </button>
        <span className="relatorio-total-filtrado">
          {tickets.length} chamados no recorte
        </span>
      </div>
      <div className="relatorio-exportacao">
        <button type="button" className="secondary-button" disabled={loading || exportando || Boolean(error) || (inicio && fim && inicio > fim)} onClick={() => exportar('csv')}>Exportar CSV</button>
        <button type="button" className="primary-button" disabled={loading || exportando || Boolean(error) || (inicio && fim && inicio > fim)} onClick={() => exportar('pdf')}>{exportando ? 'Preparando arquivo...' : 'Exportar PDF'}</button>
        <span>Exporta os chamados dos filtros atuais e a evolução mensal do ano selecionado.</span>
      </div>
      {erroExportacao && <p role="alert">{erroExportacao}</p>}
      {inicio && fim && inicio > fim && <p role="alert">A data final deve ser igual ou posterior à inicial.</p>}
      {error && (
        <div className="data-warning" role="status">
          {error}
        </div>
      )}
      <div className="metric-grid">
        <MetricCard
          icon={<Star size={21} fill="currentColor" />}
          value={rating}
          label="Avaliação média do atendimento"
          tone="metric-yellow"
        />
        <MetricCard
          icon={<Clock3 size={21} />}
          value={firstResponse}
          suffix={firstResponse === null ? "" : " min"}
          label="Tempo médio de primeira resposta"
          tone="metric-blue"
        />
        <MetricCard
          icon={<Check size={21} />}
          value={summary.slaPercent}
          suffix={summary.slaPercent === null ? "" : "%"}
          label="SLAs cumpridos no prazo"
          tone="metric-green"
        />
      </div>
      <div className="charts-grid">
        <CategoryChart categories={summary.categories} carregando={loading} />
        <PriorityChart priorities={summary.priorities} carregando={loading} />
      </div>
      <div className="empresa-graficos" style={{ marginBottom: 20 }}>
        <BarrasResumo
          carregando={loading} titulo="Chamados por origem"
          itens={agrupar("origem")}
        />
        <BarrasResumo
          carregando={loading} titulo="Chamados por técnico responsável"
          itens={agrupar("assigneeName")}
        />
      </div>
      <EvolucaoMensalChart
        trend={trend}
        years={years}
        selectedYear={selectedYear}
        onYearChange={setSelectedYear}
      />
      <MonthlyHighlights trend={trend} year={selectedYear} />
    </>
  );
}
