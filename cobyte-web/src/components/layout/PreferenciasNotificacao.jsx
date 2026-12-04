import { useToast } from '../../hooks/useToast';
import AtivarWebPush from './AtivarWebPush';
import SkeletonLoading from '../common/SkeletonLoading';
import { useEffect, useState } from 'react';
import { consultarPreferencias, salvarPreferencias } from '../../services/notificacaoService';
export default function PreferenciasNotificacao() {
  const notificar = useToast();
  const [preferencias, setPreferencias] = useState(null);
  const [erro, setErro] = useState('');
  const [salvando, setSalvando] = useState(false);
  const [tentativa, setTentativa] = useState(0);
  useEffect(() => {
    let ativo = true;
    consultarPreferencias().then(dados => { if (ativo) { setPreferencias(dados); setErro(''); } })
      .catch(() => { if (ativo) setErro('Não foi possível carregar suas preferências.'); });
    return () => { ativo = false; };
  }, [tentativa]);
  async function salvar(e) {
    e.preventDefault(); if (salvando) return; setSalvando(true); setErro('');
    try { setPreferencias(await salvarPreferencias(preferencias)); notificar({ tipo: 'sucesso', titulo: 'Preferências salvas', mensagem: 'Suas escolhas de notificações foram atualizadas.' }); }
    catch { setErro('Não foi possível salvar as preferências.'); }
    finally { setSalvando(false); }
  }
  return <div className="preferencias-reais"><h2>Preferências de notificação</h2>
    <p>Escolha quais avisos deseja receber no sistema, por e-mail e nos dispositivos ativados.</p><AtivarWebPush />
    {erro && <p role="alert">{erro}</p>}
    {!preferencias ? <>{!erro && <SkeletonLoading variante="compacto" mensagem="Carregando preferências..." />}{erro && <button onClick={() => { setErro(''); setTentativa(t => t + 1); }}>Tentar novamente</button>}</> :
    <form onSubmit={salvar}>
      {[['novasMensagens', 'Novas mensagens', 'Respostas e atualizações na conversa dos chamados.'], ['alteracoesStatus', 'Chamados e alertas', 'Abertura, triagem por IA, status, prioridade crítica e avisos de SLA próximo do vencimento.'], ['atribuicoes', 'Atribuição de chamados', 'Saiba quando um chamado for atribuído a você.']].map(([chave, nome, descricao]) =>
        <label className="preferencia-linha" key={chave}><span><strong>{nome}</strong><small>{descricao}</small></span><input type="checkbox" checked={preferencias[chave]} disabled={salvando} onChange={e => { setPreferencias(p => ({ ...p, [chave]: e.target.checked })); }} /></label>)}
      <button className="primary-button" disabled={salvando}>{salvando ? 'Salvando...' : 'Salvar preferências'}</button>
    </form>}
  </div>;
}
