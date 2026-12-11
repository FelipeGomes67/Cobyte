import { useRef, useState } from 'react';
import { useAutenticacao } from '../hooks/useAuth';
import { Trash2 } from 'lucide-react';
import api from '../services/api';
import { useListaChamados } from '../hooks/useListaChamados';
import { useEstadoUrl } from '../hooks/useEstadoUrl';
import { excluirChamadosEmLote } from '../utils/exclusaoChamados';
import ConfirmDialog from '../components/common/ConfirmDialog';
import TabelaChamados from '../components/ticket/TabelaChamados';
import '../css/ChamadosAdmin.css';

export default function ChamadosAdmin() {
  const { usuario } = useAutenticacao();
  const [busca, setBusca] = useEstadoUrl('busca', '');
  const [tentativa, setTentativa] = useState(0);
  const { tickets, loading, error, remoto } = useListaChamados('todos', tentativa);
  const [excluidos, setExcluidos] = useState([]);
  const [selecionados, setSelecionados] = useState([]);
  const [confirmacao, setConfirmacao] = useState(null);
  const [excluindo, setExcluindo] = useState(false);
  const [progresso, setProgresso] = useState({ processados: 0, total: 0 });
  const [resultado, setResultado] = useState(null);
  const emCurso = useRef(false);
  const disponiveis = tickets.filter(c => !excluidos.includes(String(c.id)));
  const [registrosSelecionados, setRegistrosSelecionados] = useState({});
  const marcados = selecionados.map(id => registrosSelecionados[id]).filter(Boolean);
  function selecionar(ids) {
    setRegistrosSelecionados(anteriores => ({ ...anteriores, ...Object.fromEntries(disponiveis.filter(c => ids.includes(String(c.id))).map(c => [String(c.id), c])) }));
    setSelecionados(ids);
  }

  async function excluir() {
    if (!confirmacao?.length || emCurso.current) return;
    emCurso.current = true;
    setExcluindo(true);
    setResultado(null);
    setProgresso({ processados: 0, total: confirmacao.length });
    try {
      const atual = await excluirChamadosEmLote(confirmacao,
        id => api.delete('/chamados/' + encodeURIComponent(id), { notificarAtualizacaoChamados: false }), setProgresso);
      const removidos = new Set(atual.removidos.map(c => c.id));
      setExcluidos(ids => [...new Set([...ids, ...removidos])]);
      setSelecionados(ids => [...new Set([...ids.filter(id => !removidos.has(id)), ...atual.falhas.map(c => c.id)])]);
      setResultado(atual);
      if (atual.removidos.length) window.dispatchEvent(new Event('cobyte-chamados-atualizados'));
    } catch {
      setResultado({ removidos: [], falhas: confirmacao.map(c => ({
        ...c, mensagem: 'Não foi possível concluir a exclusão. Atualize a lista antes de tentar novamente.',
      })), avisos: [] });
    } finally {
      setConfirmacao(null);
      emCurso.current = false;
      setExcluindo(false);
    }
  }
  const quantidade = confirmacao?.length || 0;
  const efetivamenteExcluidos = resultado?.removidos.filter(c => !c.jaAusente).length || 0;
  const ausentes = resultado?.removidos.filter(c => c.jaAusente).length || 0;
  const protocolos = confirmacao?.slice(0, 5).map(c => c.protocolo || c.id).join(', ');
  return <div className="chamados-admin">
    <div className="page-heading">
      <div><div className="eyebrow">{usuario.empresaNome || 'Sua empresa'}</div><h1>Gerenciar chamados</h1>
        <p>Consulte os chamados da sua empresa e gerencie a exclusão definitiva dos registros.</p></div>
    </div>
    {resultado && <div className={'chamados-admin-aviso' + (resultado.falhas.length ? ' chamados-admin-aviso-erro' : '')}
      role={resultado.falhas.length ? 'alert' : 'status'}>
      {efetivamenteExcluidos > 0 && <p>{efetivamenteExcluidos === 1 ? '1 chamado excluído' : efetivamenteExcluidos + ' chamados excluídos'} com seus registros vinculados.</p>}
      {ausentes > 0 && <p>{ausentes === 1 ? '1 chamado já não estava disponível.' : ausentes + ' chamados já não estavam disponíveis.'}</p>}
      {resultado.falhas.length > 0 && <>
        <p>Não foi possível excluir {resultado.falhas.length} {resultado.falhas.length === 1 ? 'chamado' : 'chamados'}. Eles continuam selecionados para nova tentativa.</p>
        <details><summary>Ver chamados não excluídos</summary><ul>{resultado.falhas.map(c => <li key={c.id}><strong>{c.protocolo}</strong>: {c.mensagem}</li>)}</ul></details>
      </>}
      {resultado.avisos.length > 0 && <details><summary>Avisos sobre arquivos vinculados</summary>
        <ul>{resultado.avisos.map((c, indice) => <li key={c.id + ':' + indice}><strong>{c.protocolo}</strong>: {c.mensagem}</li>)}</ul>
      </details>}
    </div>}

    {<TabelaChamados
      remoto={remoto} carregando={loading}
      erro={error} onTentar={() => setTentativa(v => v + 1)}
      tituloVazio="Nenhum chamado cadastrado"
      mensagemVazia="Os chamados da sua empresa aparecerão aqui quando forem criados."
      tickets={disponiveis}
      query={busca} onSearch={setBusca} ocultarEmpresa todosStatus rotaBase="/admin/chamados" tamanhoPagina={20}
      titulo="Chamados para gerenciamento"
      selecao={{ ids: marcados.map(c => String(c.id)), onAlterar: selecionar, desabilitada: excluindo,
        onExcluir: () => setConfirmacao([...marcados]) }}
      renderAcao={c => <button type="button" className="chamados-admin-excluir" disabled={excluindo}
        onClick={() => setConfirmacao([c])} aria-label={'Excluir chamado ' + c.protocolo}>
        <Trash2 size={14} aria-hidden="true" /> Excluir
      </button>}
    />}
    <ConfirmDialog open={!!confirmacao?.length}
      title={quantidade === 1 ? 'Excluir chamado definitivamente?' : 'Excluir ' + quantidade + ' chamados definitivamente?'}
      message={(quantidade === 1 ? 'O chamado ' + protocolos + ' será apagado' : 'Os ' + quantidade + ' chamados selecionados serão apagados: ' + protocolos + (quantidade > 5 ? ' e mais ' + (quantidade - 5) : ''))
        + ', incluindo mensagens, anexos, notificações, histórico, avaliação e triagem. Esta ação não pode ser desfeita.'}
      confirmLabel={excluindo ? 'Excluindo ' + progresso.processados + ' de ' + progresso.total + '...' : quantidade === 1 ? 'Excluir definitivamente' : 'Excluir ' + quantidade + ' chamados'}
      busy={excluindo} Icone={Trash2} onConfirm={excluir}
      onCancel={() => { if (!emCurso.current) setConfirmacao(null); }} />
  </div>;
}
