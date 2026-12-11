import { useState } from "react";
import { useEstadoUrl } from "../hooks/useEstadoUrl";
import { useListaChamados } from "../hooks/useListaChamados";
import { useNavigate } from "react-router-dom";
import { useAutenticacao } from "../hooks/useAuth";
import TabelaChamados from "../components/ticket/TabelaChamados";

function Heading({ title, description, action }) {
  return (
    <div className="page-heading">
      <div>
        <div className="eyebrow">Central de Suporte</div>
        <h1>{title}</h1>
        <p>{description}</p>
      </div>
      {action}
    </div>
  );
}

export function TicketsPage({ mode }) {
  const [query, setQuery] = useEstadoUrl("busca", "");
  const [tentativa, setTentativa] = useState(0);
  const {
    tickets: chamadosApi,
    loading,
    error, remoto,
  } = useListaChamados(mode === "history" ? "historico" : mode === "mine" ? "meus" : "ativos", tentativa);
  const navigate = useNavigate();
  const { usuario: user } = useAutenticacao();
  const ehSuporte =
    user?.role === "support" ||
    user?.perfil === "SUPORTE" ||
    user?.perfil === "ADMIN";
  const ehCliente = user?.perfil === "CLIENTE" || user?.role === "client";

  const tickets = chamadosApi;
  const title =
    mode === "history"
      ? "Chamados finalizados"
      : mode === "mine" || !ehSuporte
        ? "Meus chamados ativos"
        : "Chamados ativos";

  const description = mode === "history"
    ? "Consulte os chamados resolvidos, fechados e cancelados da sua empresa."
    : mode === "mine" || !ehSuporte
      ? ehCliente
        ? "Acompanhe os chamados em andamento que você abriu e responda à equipe de suporte."
        : "Acompanhe os chamados em andamento dos quais você participa como técnico."
      : "Acompanhe os chamados em aberto, em análise, em atendimento ou aguardando solicitante da sua empresa.";

  const createButton = ehCliente ? (
    <button
      className="primary-button btn-novo-chamado"
      onClick={() => navigate("/chamados/novo")}
    >
      <span>＋</span> Novo chamado
    </button>
  ) : null;
  return (
    <>
      <Heading
        title={title}
        description={description}
        action={createButton}
      />

      {(
        <TabelaChamados
          remoto={remoto} carregando={loading} tamanhoPagina={20}
          erro={error} onTentar={() => setTentativa(v => v + 1)}
          tituloVazio={mode === 'history' ? 'Nenhum chamado finalizado' : mode === 'mine' || !ehSuporte ? 'Você não tem chamados ativos' : 'Nenhum chamado ativo'}
          mensagemVazia={mode === 'history'
            ? 'Os chamados resolvidos, fechados e cancelados da sua empresa aparecerão aqui.'
            : mode === 'mine' || !ehSuporte
              ? ehCliente ? 'Os chamados que você abrir aparecerão aqui enquanto estiverem em andamento.'
                : 'Os atendimentos dos quais você participar aparecerão aqui enquanto estiverem em andamento.'
              : 'Não há chamados em andamento na sua empresa.'}
          ocultarEmpresa
          ocultarFiltroResponsavel={
            mode === "mine" || (!ehSuporte && mode !== "history")
          }
          porPrioridade={mode === "mine"}
          historico={mode === "history"}
          titulo={title}
          tickets={tickets}
          query={query}
          onSearch={setQuery}
          rotaBase="/chamados"
        />
      )}
    </>
  );
}

export function MeusChamados() {
  return <TicketsPage mode="mine" />;
}
