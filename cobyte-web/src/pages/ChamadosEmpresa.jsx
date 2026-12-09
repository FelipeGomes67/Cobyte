import EstadoConteudo from "../components/common/EstadoConteudo";
import { useState } from "react";
import { Link } from "react-router-dom";
import { useAutenticacao } from "../hooks/useAuth";
import { useListaChamados } from "../hooks/useListaChamados";
import { useEstadoUrl } from "../hooks/useEstadoUrl";
import TabelaChamados from "../components/ticket/TabelaChamados";
import "../css/ChamadosEmpresa.css";

export default function ChamadosEmpresa() {
  const { usuario } = useAutenticacao();
  const nomeEmpresa =
    usuario?.empresaNome || (typeof usuario?.empresa === "object"
      ? usuario.empresa?.nome
      : usuario?.empresa);
  const [busca, definirBusca] = useEstadoUrl("busca", "");
  const [tentativa, definirTentativa] = useState(0);
  const { tickets: lista, loading, error, remoto } = useListaChamados("ativos", tentativa);
  const dados = { chamados: lista, carregando: loading, erro: error };

  const chamados = dados.chamados;

  return (
    <div className="chamados-empresa-page">
      <div className="page-heading">
        <div>
          <div className="eyebrow">Central de Suporte</div>
          <h1>Chamados abertos</h1>
          <p>
            {nomeEmpresa
              ? `Acompanhe os chamados em andamento de ${nomeEmpresa}, incluindo os de outros solicitantes.`
              : "Acompanhe os chamados em andamento da sua empresa, incluindo os de outros solicitantes."}
          </p>
        </div>
        <Link className="primary-button" to="/chamados/novo">
          Novo chamado
        </Link>
      </div>
      {dados.erro && (
        <EstadoConteudo
          tipo="erro"
          mensagem={dados.erro}
          onTentar={() => definirTentativa((v) => v + 1)}
        />
      )}
      {(
        <TabelaChamados
          remoto={remoto} carregando={loading} tamanhoPagina={20}
          ocultarEmpresa
          tickets={chamados}
          query={busca}
          onSearch={definirBusca}
          titulo="Chamados abertos"
          rotaBase="/chamados-empresa"
        />
      )}
    </div>
  );
}
