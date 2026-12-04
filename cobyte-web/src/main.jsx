import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App.jsx';
import './index.css';
import './css/Layout.css';
import './css/Login.css';
import './css/Perfil.css';
import './css/Configuracoes.css';
import './css/Relatorios.css';
import './css/Chamados.css';
import './css/DialogConfirmacao.css';
import './css/AcessibilidadeResponsivo.css';
import { ProvedorAutenticacao } from './context/AuthContext.jsx';
import { CORES_STATUS_CSS } from './utils/chamadoVisual.js';

for (const [propriedade, valor] of Object.entries(CORES_STATUS_CSS)) {
  document.documentElement.style.setProperty(propriedade, valor);
}

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode><ProvedorAutenticacao><App /></ProvedorAutenticacao></React.StrictMode>
);
