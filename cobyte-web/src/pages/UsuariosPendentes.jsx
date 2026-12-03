import { useEffect, useRef, useState } from 'react';
import { useAutenticacao } from '../hooks/useAuth';
import { UserCheck, Users } from 'lucide-react';
import EstadoConteudo from '../components/common/EstadoConteudo';
import { listarUsuariosPendentes, aprovarUsuario } from '../services/usuarioService';
import '../css/Administracao.css';
import '../css/UsuariosPendentes.css';

export default function UsuariosPendentes() {
  const { usuario } = useAutenticacao();
  const [tentativa, setTentativa] = useState(0);
  const [estado, setEstado] = useState({ carregando: true, usuarios: [], erro: '' });
  const [salvando, setSalvando] = useState(null);
  const [erro, setErro] = useState('');
  const [mensagem, setMensagem] = useState('');
  const emCurso = useRef(false);
  useEffect(() => {
    let ativo = true;
    listarUsuariosPendentes().then(usuarios => {
      if (ativo) setEstado({ carregando: false, usuarios, erro: '' });
    }).catch(falha => {
      if (ativo) setEstado({ carregando: false, usuarios: [], erro: falha.message });
    });
    return () => { ativo = false; };
  }, [tentativa]);
  async function aprovar(usuario) {
    if (emCurso.current) return;
    emCurso.current = true; setSalvando(usuario.id); setErro(''); setMensagem('');
    try {
      await aprovarUsuario(usuario.id);
      setEstado(prev => ({ ...prev, usuarios: prev.usuarios.filter(item => item.id !== usuario.id) }));
      setMensagem('Acesso de ' + usuario.nome + ' aprovado para ' + usuario.empresaNome + '.');
    } catch (falha) { setErro(falha.message); }
    finally { emCurso.current = false; setSalvando(null); }
  }
  return <div className="pending-users-page admin-page">
    <div className="page-heading"><div><div className="eyebrow">{usuario.empresaNome || 'Sua empresa'}</div><h1>Usuários pendentes</h1><p>Revise os cadastros da sua empresa e libere o acesso da equipe.</p></div></div>
    {mensagem && <div className="admin-aviso" role="status">{mensagem}</div>}
    {erro && <div className="admin-aviso admin-erro" role="alert">{erro}</div>}
    <section className="panel pending-users-panel" aria-labelledby="pending-users-title" aria-busy={estado.carregando}>
      <div className="pending-users-heading">
        <div className="pending-users-heading-title"><Users size={20} aria-hidden="true" /><h2 id="pending-users-title">Solicitações de acesso</h2></div>
        {!estado.carregando && !estado.erro && <span className="pending-users-count">{estado.usuarios.length} {estado.usuarios.length === 1 ? 'pendente' : 'pendentes'}</span>}
      </div>
      {estado.carregando ? <EstadoConteudo tipo="carregando" mensagem="Carregando usuários pendentes..." />
        : estado.erro ? <EstadoConteudo tipo="erro" mensagem={estado.erro} onTentar={() => { setEstado(prev => ({ ...prev, carregando: true })); setTentativa(v => v + 1); }} />
        : !estado.usuarios.length ? <div className="pending-users-empty" role="status">
          <span className="pending-users-empty-icon"><UserCheck size={28} strokeWidth={1.7} aria-hidden="true" /></span>
          <h3>Nenhuma aprovação pendente</h3>
          <p>Os novos cadastros da sua empresa aparecerão aqui para você revisar e aprovar.</p>
        </div>
        : <div className="pending-users-table" role="region" tabIndex={0} aria-label="Usuários pendentes; role horizontalmente para ver todas as colunas">
          <table><thead><tr><th scope="col">Nome</th><th scope="col">E-mail</th><th scope="col">Empresa vinculada</th><th scope="col">Ação</th></tr></thead>
            <tbody>{estado.usuarios.map(usuario => <tr key={usuario.id}><td className="pending-users-name">{usuario.nome}</td><td>{usuario.email}</td><td>{usuario.empresaNome || 'Empresa vinculada'}</td>
              <td><button type="button" className="primary-button pending-users-approve" disabled={salvando != null} onClick={() => aprovar(usuario)}><UserCheck size={16} aria-hidden="true" />{salvando === usuario.id ? 'Aprovando...' : 'Aprovar acesso'}</button></td>
            </tr>)}</tbody></table></div>}
    </section>
  </div>;
}
