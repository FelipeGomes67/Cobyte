import EstadoListaVazia from '../components/common/EstadoListaVazia';
import { useEffect, useRef, useState } from 'react';
import { Building2, Plus, UserCheck, UserPlus } from 'lucide-react';
import FormModal from '../components/common/FormModal';
import EstadoConteudo from '../components/common/EstadoConteudo';
import { listarEmpresasContratantes, criarEmpresaContratante, criarAdministradorInicial } from '../services/empresaService';
import { cnpjCompleto, normalizarCnpj } from '../utils/cnpj';
import '../css/ListaChamados.css';
import '../css/Administracao.css';

export default function EmpresasContratantes() {
  const [page, setPage] = useState(0);
  const [versao, setVersao] = useState(0);
  const [estado, setEstado] = useState({ carregando: true, erro: '', dados: null });
  const [nova, setNova] = useState(false);
  const [selecionada, setSelecionada] = useState(null);
  const [salvando, setSalvando] = useState(false);
  const [erro, setErro] = useState('');
  const [aviso, setAviso] = useState('');
  const emCurso = useRef(false);
  useEffect(() => {
    const controle = new AbortController();
    listarEmpresasContratantes(page, controle.signal).then(dados => {
      if (!controle.signal.aborted) setEstado({ carregando: false, erro: '', dados });
    }).catch(falha => {
      if (!controle.signal.aborted) setEstado({ carregando: false, erro: falha.message, dados: null });
    });
    return () => controle.abort();
  }, [page, versao]);
  function atualizarPagina(proxima) { setEstado({ carregando: true, erro: '', dados: null }); setPage(proxima); setVersao(v => v + 1); }
  function fechar() { if (!emCurso.current) { setNova(false); setSelecionada(null); setErro(''); } }
  async function cadastrar(evento) {
    evento.preventDefault();
    if (emCurso.current) return;
    const form = new FormData(evento.currentTarget);
    if (!cnpjCompleto(form.get('cnpj'))) { setErro('Informe o CNPJ completo, com 14 caracteres.'); return; }
    emCurso.current = true; setSalvando(true); setErro('');
    try {
      const empresa = await criarEmpresaContratante({ nome: String(form.get('nome')).trim(), cnpj: normalizarCnpj(form.get('cnpj')) });
      setNova(false); setSelecionada(empresa);
      setAviso('Empresa cadastrada. Defina o administrador inicial para que a equipe possa começar.');
      atualizarPagina(0);
    } catch (falha) { setErro(falha.message); }
    finally { emCurso.current = false; setSalvando(false); }
  }
  async function cadastrarAdmin(evento) {
    evento.preventDefault();
    if (!selecionada || emCurso.current) return;
    const form = new FormData(evento.currentTarget);
    emCurso.current = true; setSalvando(true); setErro('');
    try {
      await criarAdministradorInicial(selecionada.id, { nome: String(form.get('nome')).trim(), email: String(form.get('email')).trim(), senha: String(form.get('senha')) });
      setEstado(prev => ({ ...prev, dados: prev.dados ? {
        ...prev.dados, content: prev.dados.content.map(e => String(e.id) === String(selecionada.id)
          ? { ...e, administradorDefinido: true } : e),
      } : null }));
      setVersao(v => v + 1);
      setAviso('Administrador inicial criado para ' + selecionada.nome + '. O acesso já está liberado.');
      setSelecionada(null);
    } catch (falha) { setErro(falha.message); }
    finally { emCurso.current = false; setSalvando(false); }
  }
  const dados = estado.dados;
  return <div className="admin-page">
    <div className="page-heading"><div><div className="eyebrow">Administração da plataforma</div><h1>Empresas contratantes</h1>
      <p>Cadastre empresas e defina o administrador inicial de cada uma.</p></div>
      <button type="button" className="primary-button admin-nova-empresa" disabled={salvando} onClick={() => { setErro(''); setNova(true); }}><Plus size={17} /> Nova empresa</button>
    </div>
    {aviso && <div className="admin-aviso" role="status">{aviso}</div>}
    <FormModal open={nova} title="Nova empresa contratante" busy={salvando} onClose={fechar}>
      {erro && <div className="admin-aviso admin-erro" role="alert">{erro}</div>}
      {nova && <form className="panel admin-form" onSubmit={cadastrar}>
        <label>Nome da empresa<input name="nome" required maxLength={255} disabled={salvando} autoComplete="organization" /></label>
        <label>CNPJ<input name="cnpj" required maxLength={18} disabled={salvando} placeholder="00.000.000/0000-00" /></label>
        <button className="primary-button" disabled={salvando}>{salvando ? 'Cadastrando...' : 'Cadastrar empresa'}</button>
        <button className="secondary-button" type="button" disabled={salvando} onClick={fechar}>Cancelar</button>
      </form>}
    </FormModal>
    <FormModal open={!!selecionada} title="Administrador inicial" busy={salvando} onClose={fechar}>
      {erro && <div className="admin-aviso admin-erro" role="alert">{erro}</div>}
      {selecionada && <form className="panel admin-form" onSubmit={cadastrarAdmin}>
        <p className="admin-empresa-selecionada"><strong>{selecionada.nome}</strong><br />{selecionada.cnpj}</p>
        <p>Crie a primeira conta ADMIN desta empresa. Empresas que já possuem administrador não aceitam um novo cadastro inicial.</p>
        <label>Nome do administrador<input name="nome" required maxLength={255} disabled={salvando} autoComplete="name" /></label>
        <label>E-mail<input name="email" type="email" required maxLength={255} disabled={salvando} autoComplete="email" /></label>
        <label>Senha inicial<input name="senha" type="password" required minLength={8} maxLength={72} disabled={salvando} autoComplete="new-password" /></label>
        <button className="primary-button" disabled={salvando}>{salvando ? 'Criando...' : 'Criar administrador'}</button>
        <button className="secondary-button" type="button" disabled={salvando} onClick={fechar}>Cancelar</button>
      </form>}
    </FormModal>
    <section className="panel tickets-panel admin-list-panel" aria-busy={estado.carregando} aria-label="Empresas contratantes">
      {estado.carregando ? <EstadoConteudo tipo="carregando" mensagem="Carregando empresas..." />
        : estado.erro ? <EstadoConteudo tipo="erro" mensagem={estado.erro} onTentar={() => atualizarPagina(page)} />
        : <>
          <div className="admin-list-heading"><h2>Empresas cadastradas</h2><span>{dados.totalElements} {dados.totalElements === 1 ? 'empresa' : 'empresas'}</span></div>
          {dados.content.length ? <div className="ticket-table-wrap admin-table" role="region" tabIndex={0} aria-label="Lista de empresas; role horizontalmente para ver todas as colunas">
            <table><thead><tr><th scope="col">Empresa</th><th scope="col">CNPJ</th><th scope="col">Situação</th><th scope="col">Administrador inicial</th></tr></thead>
              <tbody>{dados.content.map(e => <tr key={e.id}>
                <td className="admin-registro-nome"><span className="admin-editar"><Building2 size={16} aria-hidden="true" />{e.nome}</span></td><td>{e.cnpj}</td>
                <td><span className={'admin-badge ' + (e.ativa ? 'admin-badge-ativa' : 'admin-badge-inativa')}>{e.ativa ? 'Ativa' : 'Inativa'}</span></td>
                <td>{e.administradorDefinido ? <span className="admin-badge admin-badge-ativa admin-editar"><UserCheck size={15} aria-hidden="true" /> Administrador definido</span>
                  : <button type="button" className="secondary-button admin-editar" disabled={salvando || !e.ativa} aria-label={'Criar administrador inicial de ' + e.nome} onClick={() => { setErro(''); setSelecionada(e); }}><UserPlus size={16} /> Definir administrador</button>}</td>
              </tr>)}</tbody></table></div> : <EstadoListaVazia
                titulo={page > 0 ? 'Nenhuma empresa nesta página' : 'Nenhuma empresa cadastrada'}
                mensagem={page > 0 ? 'Volte à primeira página para consultar as empresas disponíveis.' : 'Cadastre a primeira empresa em Nova empresa.'}
                onPrimeiraPagina={page > 0 ? () => atualizarPagina(0) : undefined} />}
          <footer className="chamados-rodape"><span>{dados.totalElements} {dados.totalElements === 1 ? 'empresa' : 'empresas'}</span><nav className="chamados-paginacao" aria-label="Paginação de empresas">
            <button type="button" disabled={page === 0} onClick={() => atualizarPagina(page - 1)}>Anterior</button>
            <span>Página {page + 1} de {Math.max(1, dados.totalPages)}</span><button type="button" disabled={page + 1 >= dados.totalPages} onClick={() => atualizarPagina(page + 1)}>Próxima</button>
          </nav></footer>
        </>}
    </section>
  </div>;
}
