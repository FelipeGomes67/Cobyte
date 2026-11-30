import { useEffect, useRef, useState } from 'react';
import EstadoConteudo from '../components/common/EstadoConteudo';
import { listarUsuariosPendentes, aprovarUsuario } from '../services/usuarioService';
import '../css/UsuariosPendentes.css';
import '../css/Administracao.css';

export default function UsuariosPendentes() {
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
    <div className="page-heading"><div><h1>Usuários pendentes</h1><p>Confira os cadastros da sua empresa e aprove o acesso. O vínculo já foi definido pelo CNPJ no cadastro.</p></div></div>
    {mensagem && <div className="admin-aviso" role="status">{mensagem}</div>}
    {erro && <div className="admin-aviso admin-erro" role="alert">{erro}</div>}
    {estado.carregando ? <EstadoConteudo tipo="carregando" mensagem="Carregando usuários pendentes..." />
      : estado.erro ? <EstadoConteudo tipo="erro" mensagem={estado.erro} onTentar={() => { setEstado(prev => ({ ...prev, carregando: true })); setTentativa(v => v + 1); }} />
      : <section className="panel">{!estado.usuarios.length ? <EstadoConteudo mensagem="Nenhum usuário aguardando aprovação na sua empresa." />
        : <div className="pending-users-table" role="region" tabIndex={0} aria-label="Usuários pendentes; role horizontalmente para ver todas as colunas">
          <table><thead><tr><th scope="col">Nome</th><th scope="col">E-mail</th><th scope="col">Empresa vinculada</th><th scope="col">Ação</th></tr></thead>
            <tbody>{estado.usuarios.map(usuario => <tr key={usuario.id}><td>{usuario.nome}</td><td>{usuario.email}</td><td>{usuario.empresaNome || 'Empresa vinculada'}</td>
              <td><button type="button" className="primary-button" disabled={salvando != null} onClick={() => aprovar(usuario)}>{salvando === usuario.id ? 'Aprovando...' : 'Aprovar acesso'}</button></td>
            </tr>)}</tbody></table></div>}
      </section>}
  </div>;
}
