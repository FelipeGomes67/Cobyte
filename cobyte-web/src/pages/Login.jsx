import { useEffect, useRef, useState } from "react";
import { buscarEmpresaPorCnpj } from "../services/empresaService";
import { cnpjCompleto, normalizarCnpj } from "../utils/cnpj";
import { destinoAposLogin } from "../utils/rotasAdmin";
import { Link, useLocation, useNavigate } from "react-router-dom";
import {
  LoaderCircle,
  Mail,
  Lock,
  User,
  Eye,
  EyeOff,
  ArrowRight,
} from "lucide-react";
import { useAutenticacao } from "../hooks/useAuth";
import LayoutAutenticacao from "../components/layout/LayoutAutenticacao";

export default function LoginPage({ modo = "login" }) {
  const navegar = useNavigate();
  const localizacao = useLocation();
  const { autenticar, cadastrar, carregando, erroSessao } = useAutenticacao();

  const [cnpj, setCnpj] = useState("");
  const [empresa, setEmpresa] = useState(null);
  const [consultando, setConsultando] = useState(false);
  const [erroEmpresa, setErroEmpresa] = useState("");
  const consulta = useRef(null);
  useEffect(() => () => consulta.current?.abort(), []);
  const [erroLogin, definirErroLogin] = useState("");
  const [erroCadastro, definirErroCadastro] = useState("");
  const [mostrarSenha, definirMostrarSenha] = useState(false);

  const ehCadastro = modo === "cadastro";

  async function enviarLogin(evento) {
    evento.preventDefault();
    definirErroLogin("");

    const formulario = new FormData(evento.currentTarget);

    try {
      const usuario = await autenticar(formulario.get("email"), formulario.get("senha"));
      const destino = localizacao.state?.from;

      navegar(
        destinoAposLogin(usuario.perfil, destino),
        { replace: true },
      );
    } catch (erro) {
      definirErroLogin(
        erro.message || "Credenciais inválidas. Verifique seu e-mail e senha.",
      );
    }
  }

  async function enviarCadastro(evento) {
    evento.preventDefault();
    definirErroCadastro("");

    const formulario = new FormData(evento.currentTarget);

    if (!empresa || normalizarCnpj(empresa.cnpj) !== normalizarCnpj(cnpj)) {
      definirErroCadastro("Consulte o CNPJ e confirme a empresa antes de cadastrar.");
      return;
    }
    try {
      await cadastrar({
        nome: formulario.get("nome"),
        email: formulario.get("email"),
        senha: formulario.get("senha"),
        empresaInformada: empresa.nome,
        cnpj: normalizarCnpj(cnpj),
      });

      navegar("/login", { replace: true, state: { mensagemCadastro:
        "Cadastro recebido. Aguarde a aprovação da equipe da sua empresa antes de fazer login." } });
    } catch (erro) {
      definirErroCadastro(
        erro.message || "Não foi possível concluir o cadastro.",
      );
    }
  }

  async function consultarEmpresa() {
    consulta.current?.abort();
    const controle = new AbortController();
    consulta.current = controle;
    setConsultando(true); setErroEmpresa(""); setEmpresa(null); definirErroCadastro("");
    try {
      const oficial = await buscarEmpresaPorCnpj(cnpj, controle.signal);
      if (!controle.signal.aborted) setEmpresa(oficial);
    } catch (erro) {
      if (!controle.signal.aborted) setErroEmpresa(erro.message);
    } finally { if (!controle.signal.aborted) setConsultando(false); }
  }

  return (
    <LayoutAutenticacao>
          <form
            className="cartao-autenticacao"
            onSubmit={ehCadastro ? enviarCadastro : enviarLogin}
          >
            <div className="cabecalho-autenticacao">
              <h2>{ehCadastro ? "Crie sua conta" : "Acesse sua plataforma"}</h2>
              <p>
                {ehCadastro
                  ? "Consulte o CNPJ da sua empresa e solicite seu acesso. A equipe precisa aprovar o cadastro."
                  : "Entre com suas credenciais para continuar."}
              </p>
            </div>

            <div className="campos-autenticacao">
              {ehCadastro && (
                <div className="campo-autenticacao">
                  <label htmlFor="cnpj-cadastro">CNPJ da empresa</label>
                  <div className="cadastro-cnpj-consulta">
                    <input id="cnpj-cadastro" name="cnpj" required maxLength={18} value={cnpj}
                      disabled={carregando} placeholder="00.000.000/0000-00"
                      onChange={e => { consulta.current?.abort(); setCnpj(e.target.value); setEmpresa(null); setErroEmpresa(""); setConsultando(false); }} />
                    <button className="secondary-button" type="button" disabled={consultando || carregando || !cnpjCompleto(cnpj)} onClick={consultarEmpresa}>
                      {consultando ? "Consultando..." : "Consultar"}
                    </button>
                  </div>
                  {erroEmpresa && <p className="mensagem-autenticacao mensagem-erro" role="alert">{erroEmpresa}</p>}
                  {empresa && <p className="cadastro-empresa-encontrada" role="status"><strong>{empresa.nome}</strong><span>Empresa encontrada · {empresa.cnpj}</span></p>}
                </div>
              )}
              {ehCadastro && (
                <div className="campo-autenticacao">
                  <label htmlFor="nome">Nome completo</label>
                  <div className="envoltorio-campo">
                    <User size={18} className="icone-campo" />
                    <input
                      id="nome"
                      name="nome"
                      type="text"
                      placeholder="Ex: João da Silva"
                      required
                      minLength={2}
                      maxLength={255}
                      autoComplete="name"
                    />
                  </div>
                </div>
              )}

              <div className="campo-autenticacao">
                <label htmlFor="email">E-mail</label>
                <div className="envoltorio-campo">
                  <Mail size={18} className="icone-campo" />
                  <input
                    id="email"
                    name="email"
                    type="email"
                    placeholder="Ex: joao@email.com"
                    required
                    maxLength={255}
                    autoComplete={ehCadastro ? "email" : "username"}
                  />
                </div>
              </div>

              <div className="campo-autenticacao">
                <label htmlFor="senha">Senha</label>
                <div className="envoltorio-campo">
                  <Lock size={18} className="icone-campo" />
                  <input
                    id="senha"
                    name="senha"
                    type={mostrarSenha ? "text" : "password"}
                    placeholder="Insira sua senha"
                    required
                    minLength={ehCadastro ? 8 : undefined}
                    maxLength={ehCadastro ? 72 : undefined}
                    autoComplete={
                      ehCadastro ? "new-password" : "current-password"
                    }
                  />

                  <button
                    type="button"
                    className="botao-visualizar-senha"
                    onClick={() => definirMostrarSenha(!mostrarSenha)}
                    aria-label={
                      mostrarSenha ? "Ocultar senha" : "Mostrar senha"
                    }
                  >
                    {mostrarSenha ? <EyeOff size={16} /> : <Eye size={16} />}
                  </button>
                </div>

                {ehCadastro && (
                  <span className="dica-senha">Mínimo de 8 caracteres.</span>
                )}

                {!ehCadastro && (
                  <div className="recuperar-senha">
                    <Link to="/esqueci-senha">Esqueceu sua senha?</Link>
                  </div>
                )}
              </div>
            </div>

            {!ehCadastro && localizacao.state?.mensagemCadastro && <p className="mensagem-autenticacao cadastro-sucesso" role="status">{localizacao.state.mensagemCadastro}</p>}
            {erroSessao && (
              <p className="mensagem-autenticacao mensagem-erro" role="alert">
                {erroSessao}
              </p>
            )}
            {erroLogin && (
              <p className="mensagem-autenticacao mensagem-erro" role="alert">
                {erroLogin}
              </p>
            )}
            {erroCadastro && (
              <p className="mensagem-autenticacao mensagem-erro" role="alert">
                {erroCadastro}
              </p>
            )}

            <button
              className="botao-principal"
              type="submit"
              disabled={carregando || (ehCadastro && (!empresa || consultando))}
            >
              {carregando ? (
                <>
                  <LoaderCircle size={18} className="carregando" />
                  {ehCadastro ? "Cadastrando..." : "Entrando..."}
                </>
              ) : (
                <>
                  {ehCadastro ? "Cadastrar" : "Entrar"}
                  <ArrowRight size={16} />
                </>
              )}
            </button>

            <div className="rodape-autenticacao">
              <p className="link-autenticacao">
                {ehCadastro ? (
                  <>
                    Já tem uma conta? <Link to="/login">Faça login</Link>
                  </>
                ) : (
                  <>
                    Não tem uma conta? <Link to="/cadastro">Cadastre-se</Link>
                  </>
                )}
              </p>
            </div>
          </form>
    </LayoutAutenticacao>
  );
}
