import EstadoListaVazia from '../components/common/EstadoListaVazia';
import { useEffect, useRef, useState } from 'react';
import { Pencil, Plus, UserCheck, UserX } from 'lucide-react';
import FormModal from '../components/common/FormModal';
import ConfirmDialog from '../components/common/ConfirmDialog';
import EstadoConteudo from '../components/common/EstadoConteudo';
import { useAutenticacao } from '../hooks/useAuth';
import { listarUsuariosEmpresa, criarUsuarioEmpresa, editarUsuarioEmpresa, alterarAcessoUsuario } from '../services/usuarioService';
import '../css/ListaChamados.css';
import '../css/Administracao.css';

export default function Administracao() {
  const { usuario } = useAutenticacao();
  const [busca, setBusca] = useState('');
  const [perfil, setPerfil] = useState('');
  const [page, setPage] = useState(0);
  const [versao, setVersao] = useState(0);
  const [estado, setEstado] = useState({ carregando: true, dados: null, erro: '' });
  const [modal, setModal] = useState(null);
  const [alvoAcesso, setAlvoAcesso] = useState(null);
  const [salvando, setSalvando] = useState(false);
  const [aviso, setAviso] = useState('');
  const [erroAcao, setErroAcao] = useState('');
  const [confirmando, setConfirmando] = useState(false);
  const emCurso = useRef(false);
  useEffect(() => {
    const controle = new AbortController();
    const timer = setTimeout(async () => {
      setEstado({ carregando: true, dados: null, erro: '' });
      try {
        const dados = await listarUsuariosEmpresa({ page, busca, perfil }, controle.signal);
        if (!controle.signal.aborted) setEstado({ carregando: false, dados, erro: '' });
      } catch (erro) {
        if (!controle.signal.aborted) setEstado({ carregando: false, dados: null, erro: erro.message });
      }
    }, 250);
    return () => { controle.abort(); clearTimeout(timer); };
  }, [page, busca, perfil, versao]);
  function abrirModal(item) {
    setModal(item ? { ...item, novo: false } : { novo: true, nome: '', email: '', senha: '', perfil: 'CLIENTE' });
    setErroAcao(''); setConfirmando(false);
  }
  function fecharModal() { if (!emCurso.current) { setModal(null); setErroAcao(''); setConfirmando(false); } }
  async function salvar(evento) {
    evento.preventDefault();
    if (emCurso.current) return;
    if (!modal.novo && !confirmando) { setConfirmando(true); return; }
    emCurso.current = true; setSalvando(true); setErroAcao('');
    try {
      if (modal.novo) await criarUsuarioEmpresa({ nome: modal.nome.trim(), email: modal.email.trim(), senha: modal.senha, perfil: modal.perfil });
      else await editarUsuarioEmpresa(modal.id, modal.perfil, usuario.empresaId);
      setAviso(modal.novo ? 'Usuário cadastrado e acesso liberado para sua empresa.' : 'Perfil de acesso atualizado.');
      setModal(null); setConfirmando(false); setVersao(v => v + 1);
    } catch (erro) { setErroAcao(erro.message); }
    finally { emCurso.current = false; setSalvando(false); }
  }
  async function confirmarAcesso() {
    if (!alvoAcesso || emCurso.current) return;
    emCurso.current = true; setSalvando(true); setErroAcao('');
    try {
      await alterarAcessoUsuario(alvoAcesso.id, !alvoAcesso.aprovado);
      setAviso(alvoAcesso.aprovado ? 'Acesso desativado e sessões encerradas.' : 'Acesso ativado.');
      setAlvoAcesso(null); setVersao(v => v + 1);
    } catch (erro) { setAlvoAcesso(null); setErroAcao(erro.message); }
    finally { emCurso.current = false; setSalvando(false); }
  }
  const dados = estado.dados;
  const temFiltros = Boolean(busca.trim() || perfil);
  return <div className="admin-page">
    <div className="page-heading"><div><div className="eyebrow">{usuario.empresaNome || 'Sua empresa'}</div>
      <h1>Gerenciar usuários</h1><p>Gerencie os clientes e a equipe de suporte da sua empresa.</p></div>
      <button className="primary-button admin-nova-empresa" type="button" disabled={salvando} onClick={() => abrirModal()}><Plus size={17} /> Novo usuário</button>
    </div>
    {aviso && <div className="admin-aviso" role="status">{aviso}</div>}
    {erroAcao && !modal && <div className="admin-aviso admin-erro" role="alert">{erroAcao}</div>}
    <section className="chamados-filtros admin-filters" aria-label="Filtros de usuários">
      <label>Buscar por nome ou e-mail<input type="search" value={busca} onChange={e => { setBusca(e.target.value); setPage(0); }} placeholder="Pesquisar na sua empresa" /></label>
      <label>Perfil<select value={perfil} onChange={e => { setPerfil(e.target.value); setPage(0); }}>
        <option value="">Todos os perfis</option><option value="CLIENTE">Cliente</option><option value="SUPORTE">Suporte</option><option value="ADMIN">Admin</option>
      </select></label>
    </section>
    <FormModal open={!!modal} title={modal?.novo ? 'Novo usuário' : 'Editar perfil de acesso'} busy={salvando} onClose={fecharModal}>
      {erroAcao && <div className="admin-aviso admin-erro" role="alert">{erroAcao}</div>}
      {modal && <form className="panel admin-form" onSubmit={salvar}>
        {modal.novo ? <>
          <label>Nome<input required maxLength={255} value={modal.nome} onChange={e => setModal({ ...modal, nome: e.target.value })} disabled={salvando} autoComplete="name" /></label>
          <label>E-mail<input type="email" required maxLength={255} value={modal.email} onChange={e => setModal({ ...modal, email: e.target.value })} disabled={salvando} autoComplete="email" /></label>
          <label>Senha inicial<input type="password" required minLength={8} maxLength={72} value={modal.senha} onChange={e => setModal({ ...modal, senha: e.target.value })} disabled={salvando} autoComplete="new-password" /></label>
        </> : <><h2>{modal.nome}</h2><p>{modal.email}</p></>}
        <label>Perfil<select value={modal.perfil} disabled={salvando} onChange={e => { setModal({ ...modal, perfil: e.target.value }); setConfirmando(false); }}>
          <option value="CLIENTE">Cliente</option><option value="SUPORTE">Suporte</option>
        </select></label>
        <p>Empresa: {usuario.empresaNome || usuario.empresa || 'Sua empresa'}</p>
        {confirmando && <p role="alert">Confirme a mudança de perfil de {modal.nome}. As sessões atuais serão encerradas quando as permissões mudarem.</p>}
        <button className="primary-button" disabled={salvando}>{salvando ? 'Salvando...' : modal.novo ? 'Cadastrar usuário' : confirmando ? 'Confirmar alteração' : 'Salvar alteração'}</button>
        <button type="button" className="secondary-button" disabled={salvando} onClick={fecharModal}>Cancelar</button>
      </form>}
    </FormModal>
    <section className="panel tickets-panel admin-list-panel" aria-label="Usuários da empresa" aria-busy={estado.carregando}>
      {estado.carregando ? <EstadoConteudo tipo="carregando" mensagem="Carregando usuários..." />
        : estado.erro ? <EstadoConteudo tipo="erro" mensagem={estado.erro} onTentar={() => setVersao(v => v + 1)} />
        : <>
          <div className="admin-list-heading"><h2>Usuários da empresa</h2><span>{dados.totalElements} {dados.totalElements === 1 ? 'usuário' : 'usuários'}</span></div>
          {dados.content.length ? <div className="ticket-table-wrap admin-table" role="region" tabIndex={0} aria-label="Lista de usuários; role horizontalmente para ver todas as colunas">
            <table><thead><tr><th scope="col">Nome</th><th scope="col">E-mail</th><th scope="col">Perfil</th><th scope="col">Acesso</th><th scope="col">Ações</th></tr></thead>
              <tbody>{dados.content.map(item => <tr key={item.id}>
                <td className="admin-registro-nome">{item.nome}</td><td>{item.email}</td>
                <td><span className={'admin-badge admin-badge-' + item.perfil.toLowerCase()}>{({ CLIENTE: 'Cliente', SUPORTE: 'Suporte', ADMIN: 'Admin' })[item.perfil]}</span></td>
                <td><span className={'admin-badge ' + (item.aprovado ? 'admin-badge-ativa' : 'admin-badge-inativa')}>{item.aprovado ? 'Liberado' : 'Pendente / inativo'}</span></td>
                <td>{['CLIENTE', 'SUPORTE'].includes(item.perfil) ? <div className="admin-acoes">
                  <button type="button" className="chamado-ver-detalhes admin-editar" disabled={salvando} onClick={() => abrirModal(item)} aria-label={'Editar perfil de ' + item.nome}><Pencil size={14} /> Editar</button>
                  <button type="button" className="secondary-button admin-editar" disabled={salvando} onClick={() => { setErroAcao(''); setAlvoAcesso(item); }} aria-label={(item.aprovado ? 'Desativar' : 'Ativar') + ' acesso de ' + item.nome}>
                    {item.aprovado ? <UserX size={14} /> : <UserCheck size={14} />}{item.aprovado ? 'Desativar' : 'Ativar'}
                  </button>
                </div> : <span className="admin-info">Conta administradora</span>}</td>
              </tr>)}</tbody></table></div> : page > 0
            ? <EstadoListaVazia titulo="Nenhum usuário nesta página" mensagem="A lista pode ter mudado. Volte à primeira página para consultar os usuários."
                onPrimeiraPagina={() => setPage(0)} />
            : <EstadoListaVazia filtrado={temFiltros}
                titulo={temFiltros ? 'Nenhum usuário para os filtros' : 'Nenhum usuário cadastrado'}
                mensagem={temFiltros ? 'Altere a busca ou limpe os filtros para consultar a equipe.' : 'Cadastre a equipe em Novo usuário para começar.'}
                onLimpar={() => { setBusca(''); setPerfil(''); setPage(0); }} />}
          <footer className="chamados-rodape"><span>{dados.totalElements} {dados.totalElements === 1 ? 'usuário' : 'usuários'}</span><nav className="chamados-paginacao" aria-label="Paginação de usuários">
            <button type="button" disabled={page === 0} onClick={() => setPage(p => p - 1)}>Anterior</button>
            <span>Página {page + 1} de {Math.max(1, dados.totalPages)}</span>
            <button type="button" disabled={page + 1 >= dados.totalPages} onClick={() => setPage(p => p + 1)}>Próxima</button>
          </nav></footer>
        </>}
    </section>
    <ConfirmDialog open={!!alvoAcesso} busy={salvando} title={alvoAcesso?.aprovado ? 'Desativar acesso?' : 'Ativar acesso?'}
      message={alvoAcesso?.aprovado ? 'O acesso de ' + alvoAcesso.nome + ' será bloqueado e suas sessões serão encerradas.' : 'Liberar o acesso de ' + (alvoAcesso?.nome || '') + ' à sua empresa?'}
      confirmLabel={salvando ? 'Salvando...' : 'Confirmar'} onConfirm={confirmarAcesso} onCancel={() => { if (!emCurso.current) setAlvoAcesso(null); }} />
  </div>;
}
