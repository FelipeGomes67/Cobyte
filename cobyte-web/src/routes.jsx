import { lazy, Suspense } from 'react';
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import AppLayout from './components/layout/AppLayout';
import AvisoCarregamentoDados from './components/common/AvisoCarregamentoDados';
import UsuariosPendentes from './pages/UsuariosPendentes';
import LoginPage from './pages/Login';
import EsqueciSenha from './pages/EsqueciSenha';
import RedefinirSenha from './pages/RedefinirSenha';
import { TicketsPage } from './pages/Chamados';
import MeusChamados from './pages/MeusChamados';
import ChamadosEmpresa from './pages/ChamadosEmpresa';
import NovoChamado from './pages/NovoChamado';
import Notificacoes from './pages/Notificacoes';
import { useAutenticacao } from './hooks/useAuth';
import { obterToken } from './services/api';
import { rotaInicial, rotaPermitidaPerfil } from './utils/rotasAdmin';

const ChamadosAdmin = lazy(() => import('./pages/ChamadosAdmin'));
const Administracao = lazy(() => import('./pages/Administracao'));
const QualidadeAtendimento = lazy(() => import('./pages/QualidadeAtendimento'));
const AuditoriaEmpresa = lazy(() => import('./pages/AuditoriaEmpresa'));
const ConfiguracaoEmpresa = lazy(() => import('./pages/ConfiguracaoEmpresa'));
const EmpresasContratantes = lazy(() => import('./pages/EmpresasContratantes'));
const ProfilePage = lazy(() => import('./pages/Perfil'));
const ReportsPage = lazy(() => import('./pages/Relatorios'));
const SettingsPage = lazy(() => import('./pages/Configuracoes'));
const DashboardAdmin = lazy(() => import('./pages/DashboardAdmin'));
const DashboardPage = lazy(() => import('./pages/Dashboard'));
const DetalhesChamado = lazy(() => import('./pages/DetalhesChamado'));

export function ProtectedRoute() {
  const { usuario, inicializando } = useAutenticacao();
  const localizacao = useLocation();
  const token = obterToken();

  // Sem token salvo no localStorage -> redireciona imediatamente para /login
  if (!token) {
    return <Navigate to="/login" replace state={{ from: localizacao.pathname }} />;
  }

  // Enquanto inicializa e valida o token existente com a API
  if (inicializando) {
    return <main className="auth-screen"><AvisoCarregamentoDados carregando mensagem="Validando sessão..." /></main>;
  }

  // Se a inicialização terminou e não há usuário válido autenticado
  if (!usuario) {
    return <Navigate to="/login" replace state={{ from: localizacao.pathname }} />;
  }

  if (!rotaPermitidaPerfil(usuario.perfil, localizacao.pathname)) {
    return <Navigate to={rotaInicial(usuario.perfil)} replace />;
  }
  return <AppLayout key={[usuario.id, usuario.perfil, usuario.empresaId].join(':')} />;
}

export function ExigirSuporte({ children }) {
  const { usuario } = useAutenticacao();
  const ehSuporte = ['SUPORTE', 'ADMIN'].includes(usuario?.perfil);
  return ehSuporte ? children : <Navigate to={rotaInicial(usuario?.perfil)} replace />;
}

export function ExigirAdmin({ children }) {
  const { usuario } = useAutenticacao();
  return usuario?.perfil === 'ADMIN' ? children : <Navigate to={rotaInicial(usuario?.perfil)} replace />;
}

export function ExigirSuperAdmin({ children }) {
  const { usuario } = useAutenticacao();
  return usuario?.perfil === 'SUPER_ADMIN' ? children : <Navigate to={rotaInicial(usuario?.perfil)} replace />;
}

export function ExigirCliente({ children }) {
  const { usuario } = useAutenticacao();
  const ehCliente =
    usuario?.perfil === 'CLIENTE' ||
    usuario?.role === 'client';
  return ehCliente ? children : <Navigate to="/chamados" replace />;
}

export function PublicRoute({ children }) {
  const { usuario, inicializando } = useAutenticacao();
  const token = obterToken();

  if (token && inicializando) {
    return <main className="auth-screen"><AvisoCarregamentoDados carregando mensagem="Validando sessão..." /></main>;
  }

  if (usuario && token) {
    return <Navigate to={rotaInicial(usuario?.perfil)} replace />;
  }

  return children;
}

function RotaRaiz() {
  const { usuario, inicializando } = useAutenticacao();
  const token = obterToken();

  if (token && inicializando) {
    return <main className="auth-screen"><AvisoCarregamentoDados carregando mensagem="Validando sessão..." /></main>;
  }

  return usuario && token ? <Navigate to={rotaInicial(usuario?.perfil)} replace /> : <Navigate to="/login" replace />;
}

export default function RotasAplicacao() {
  return (
    <BrowserRouter>
      <Suspense fallback={<main className="auth-screen"><AvisoCarregamentoDados carregando mensagem="Abrindo página..." /></main>}>
      <Routes>
        <Route path="/" element={<RotaRaiz />} />
        <Route path="/esqueci-senha" element={<PublicRoute><EsqueciSenha /></PublicRoute>} />
        <Route path="/redefinir-senha" element={<RedefinirSenha />} />
        <Route
          path="/login"
          element={
            <PublicRoute>
              <LoginPage key="login" modo="login" />
            </PublicRoute>
          }
        />
        <Route
          path="/cadastro"
          element={
            <PublicRoute>
              <LoginPage key="cadastro" modo="cadastro" />
            </PublicRoute>
          }
        />
        <Route element={<ProtectedRoute />}>
          <Route path="/admin/chamados" element={<ExigirAdmin><ChamadosAdmin /></ExigirAdmin>} />
          <Route path="/admin/chamados/:id" element={<ExigirAdmin><DetalhesChamado /></ExigirAdmin>} />
          <Route path="/admin/dashboard" element={<ExigirAdmin><DashboardAdmin /></ExigirAdmin>} />
          <Route path="/admin/usuarios" element={<ExigirAdmin><Administracao /></ExigirAdmin>} />
          <Route path="/admin/qualidade" element={<ExigirAdmin><QualidadeAtendimento /></ExigirAdmin>} />
          <Route path="/admin/auditoria" element={<ExigirAdmin><AuditoriaEmpresa /></ExigirAdmin>} />
          <Route path="/admin/empresas" element={<ExigirAdmin><Navigate to="/admin/empresa" replace /></ExigirAdmin>} />
          <Route path="/admin/empresa" element={<ExigirAdmin><ConfiguracaoEmpresa /></ExigirAdmin>} />
          <Route path="/super-admin/empresas" element={<ExigirSuperAdmin><EmpresasContratantes /></ExigirSuperAdmin>} />
          <Route path="/usuarios-pendentes" element={<ExigirSuporte><UsuariosPendentes /></ExigirSuporte>} />
          <Route path="/notificacoes" element={<Notificacoes />} />
          <Route path="/chamado/:id" element={<DetalhesChamado />} />
          <Route path="/chamados/:id" element={<DetalhesChamado />} />
          <Route path="/dashboard" element={<DashboardPage />} />
          <Route path="/dashboard/:ticketId" element={<DetalhesChamado />} />
          <Route path="/chamados" element={<TicketsPage key="ativos" mode="all" />} />
          <Route path="/todos-chamados" element={<TicketsPage key="ativos" mode="all" />} />
          <Route
            path="/chamados/novo"
            element={
              <ExigirCliente>
                <NovoChamado />
              </ExigirCliente>
            }
          />
          <Route
            path="/novo-chamado"
            element={
              <ExigirCliente>
                <NovoChamado />
              </ExigirCliente>
            }
          />
          <Route path="/chamados/:ticketId" element={<DetalhesChamado />} />
          <Route path="/todos-chamados/:ticketId" element={<DetalhesChamado />} />
          <Route path="/meus-chamados" element={<MeusChamados />} />
          <Route path="/chamados-empresa/:id" element={<ExigirCliente><DetalhesChamado /></ExigirCliente>} />
          <Route path="/chamados-empresa" element={<ExigirCliente><ChamadosEmpresa /></ExigirCliente>} />
          <Route path="/meus-chamados/:ticketId" element={<DetalhesChamado />} />
          <Route path="/historico" element={<TicketsPage key="finalizados" mode="history" />} />
          <Route path="/historico/:ticketId" element={<DetalhesChamado />} />
          <Route
            path="/relatorios"
            element={
              <ExigirSuporte>
                <ReportsPage />
              </ExigirSuporte>
            }
          />
          <Route path="/configuracoes" element={<SettingsPage />} />
          <Route path="/perfil" element={<ProfilePage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Route>
      </Routes>
      </Suspense>
    </BrowserRouter>
  );
}
