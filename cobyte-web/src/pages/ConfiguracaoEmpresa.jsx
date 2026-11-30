import { useEffect, useRef, useState } from 'react';
import { Building2, Clock3, LoaderCircle, Save, Sparkles } from 'lucide-react';
import { useAutenticacao } from '../hooks/useAuth';
import EstadoConteudo from '../components/common/EstadoConteudo';
import { obterConfiguracaoEmpresa, gerarInstrucoesEmpresa, salvarInstrucoesEmpresa, salvarPoliticaSla, restaurarPoliticaSla } from '../services/empresaService';
import '../css/Administracao.css';
import '../css/ConfiguracaoEmpresa.css';

const nomes = { CRITICA: 'Crítica', ALTA: 'Alta', MEDIA: 'Média', BAIXA: 'Baixa', MELHORIA: 'Melhoria' };
export default function ConfiguracaoEmpresa() {
  const { usuario } = useAutenticacao();
  const [estado, setEstado] = useState({ carregando: true, erro: '', politicas: [] });
  const [tentativa, setTentativa] = useState(0);
  const [instrucoes, setInstrucoes] = useState('');
  const [salvas, setSalvas] = useState('');
  const [descricaoNegocio, setDescricaoNegocio] = useState('');
  const [edicoes, setEdicoes] = useState({});
  const [ocupado, setOcupado] = useState('');
  const [aviso, setAviso] = useState('');
  const [erro, setErro] = useState('');
  const emCurso = useRef(false);
  const controleGeracao = useRef(null);
  const campoInstrucoes = useRef(null);
  useEffect(() => {
    const controle = new AbortController();
    obterConfiguracaoEmpresa(controle.signal).then(dados => {
      if (!controle.signal.aborted) {
        setEstado({ carregando: false, erro: '', politicas: dados.politicas });
        setInstrucoes(dados.instrucoes); setSalvas(dados.instrucoes); setEdicoes({});
      }
    }).catch(falha => {
      if (!controle.signal.aborted) setEstado({ carregando: false, erro: falha.message, politicas: [] });
    });
    return () => { controle.abort(); controleGeracao.current?.abort(); };
  }, [tentativa]);
  async function gerarIa(evento) {
    evento.preventDefault();
    if (emCurso.current) return;
    const descricao = descricaoNegocio.trim();
    if (descricao.length < 10 || descricao.length > 1000) {
      setErro('Descreva o negócio com 10 a 1000 caracteres.');
      return;
    }
    const controle = new AbortController();
    controleGeracao.current = controle;
    emCurso.current = true; setOcupado('geracao-ia'); setErro(''); setAviso('');
    try {
      const texto = await gerarInstrucoesEmpresa(descricao, controle.signal);
      if (controle.signal.aborted) return;
      setInstrucoes(texto);
      setAviso('Sugestão gerada. Revise o texto abaixo e clique em Salvar diretrizes para aplicar à empresa.');
      requestAnimationFrame(() => campoInstrucoes.current?.focus());
    } catch (falha) {
      if (!controle.signal.aborted) setErro(falha.message);
    } finally {
      emCurso.current = false;
      if (!controle.signal.aborted) setOcupado('');
      if (controleGeracao.current === controle) controleGeracao.current = null;
    }
  }

  async function salvarIa(evento) {
    evento.preventDefault();
    if (emCurso.current) return;
    emCurso.current = true; setOcupado('ia'); setErro(''); setAviso('');
    try {
      const dados = await salvarInstrucoesEmpresa(instrucoes);
      const texto = dados.instrucoesIa || '';
      setInstrucoes(texto); setSalvas(texto);
      setAviso('Diretrizes salvas. Serão usadas nas próximas aberturas e reclassificações.');
    } catch (falha) { setErro(falha.message); }
    finally { emCurso.current = false; setOcupado(''); }
  }
  function editar(politica, campo, valor) {
    setEdicoes(prev => ({ ...prev, [politica.prioridade]: { ...(prev[politica.prioridade] || politica), [campo]: valor } }));
  }
  async function salvarSla(evento, politica, restaurar = false) {
    evento.preventDefault();
    if (emCurso.current) return;
    const dados = edicoes[politica.prioridade] || politica;
    const primeira = Number(dados.minutosPrimeiraResposta), resolucao = Number(dados.minutosResolucao);
    setErro(''); setAviso('');
    if (!restaurar && (!Number.isInteger(primeira) || !Number.isInteger(resolucao) || primeira < 1
      || resolucao > 525600 || primeira > resolucao)) {
      setErro('Informe prazos inteiros de 1 a 525600 minutos. A primeira resposta não pode superar a resolução.');
      return;
    }
    emCurso.current = true; setOcupado(politica.prioridade);
    try {
      const atual = restaurar ? await restaurarPoliticaSla(politica.prioridade) : await salvarPoliticaSla(politica.prioridade,
        { minutosPrimeiraResposta: primeira, minutosResolucao: resolucao });
      setEstado(prev => ({ ...prev, politicas: prev.politicas.map(p => p.prioridade === atual.prioridade ? atual : p) }));
      setEdicoes(prev => { const copia = { ...prev }; delete copia[politica.prioridade]; return copia; });
      setAviso('SLA de prioridade ' + nomes[politica.prioridade].toLowerCase() + (restaurar ? ' restaurado para o padrão.' : ' salvo.'));
    } catch (falha) { setErro(falha.message); }
    finally { emCurso.current = false; setOcupado(''); }
  }
  return <div className="admin-page empresa-config-page">
    <div className="page-heading"><div><div className="eyebrow">{usuario.empresaNome || 'Sua empresa'}</div>
      <h1>Configurações da empresa</h1><p>Ajuste as diretrizes de triagem e os prazos do atendimento da sua equipe.</p></div></div>
    {estado.carregando ? <EstadoConteudo tipo="carregando" mensagem="Carregando configurações..." />
      : estado.erro ? <EstadoConteudo tipo="erro" mensagem={estado.erro} onTentar={() => { setEstado(prev => ({ ...prev, carregando: true })); setTentativa(v => v + 1); }} />
      : <>
        <div className="panel empresa-identidade"><Building2 size={24} aria-hidden="true" /><div><strong>{usuario.empresaNome || usuario.empresa || 'Sua empresa'}</strong><p>As alterações se aplicam somente a esta empresa.</p></div></div>
        {aviso && <div className="admin-aviso" role="status">{aviso}</div>}
        {erro && <div className="admin-aviso admin-erro" role="alert">{erro}</div>}
        <section className="panel empresa-config-card"><header><Sparkles size={22} aria-hidden="true" /><div><h2>Diretrizes da triagem por IA</h2><p>Descreva o segmento, os processos essenciais e o impacto de suas falhas. A IA considera esse contexto junto ao relato, sem presumir incidentes.</p></div></header>
          <form className="empresa-gerador-ia" onSubmit={gerarIa} aria-busy={ocupado === 'geracao-ia'}>
            <div className="empresa-gerador-titulo"><Sparkles size={18} aria-hidden="true" /><h3>Comece com uma sugestão da IA</h3></div>
            <label htmlFor="descricao-negocio">Descreva o ramo, horário e sistemas principais da empresa</label>
            <textarea id="descricao-negocio" rows={3} required minLength={10} maxLength={1000}
              value={descricaoNegocio} disabled={!!ocupado} aria-describedby="geracao-ia-ajuda"
              onChange={e => setDescricaoNegocio(e.target.value)}
              placeholder="Informe o que sua empresa faz, quando opera e quais processos não podem parar." />
            <p id="geracao-ia-ajuda">A sugestão substituirá o texto abaixo para sua revisão. Nada será salvo automaticamente.</p>
            <div className="empresa-form-footer">
              <small>{descricaoNegocio.length}/1000 caracteres</small>
              <button type="submit" className="secondary-button admin-editar"
                disabled={!!ocupado || descricaoNegocio.trim().length < 10}>
                {ocupado === 'geracao-ia' ? <LoaderCircle size={17} className="empresa-gerador-spinner" aria-hidden="true" /> : <Sparkles size={17} aria-hidden="true" />}
                {ocupado === 'geracao-ia' ? 'Gerando diretrizes...' : 'Gerar diretrizes com IA'}
              </button>
            </div>
            {ocupado === 'geracao-ia' && <p className="empresa-gerador-status" role="status">Preparando uma sugestão para o seu negócio. Isso pode levar até um minuto.</p>}
          </form>
          <form onSubmit={salvarIa}><label htmlFor="instrucoes-empresa">Contexto da empresa</label>
            <textarea ref={campoInstrucoes} id="instrucoes-empresa" rows={8} maxLength={6000} value={instrucoes} disabled={!!ocupado} onChange={e => setInstrucoes(e.target.value)} placeholder="Informe quais processos e serviços são essenciais para a operação da empresa." />
            <div className="empresa-form-footer"><small>{instrucoes.length}/6000 caracteres · Em branco: critérios gerais de suporte.</small>
              <button className="primary-button admin-editar" disabled={!!ocupado || instrucoes === salvas}><Save size={16} />{ocupado === 'ia' ? 'Salvando...' : 'Salvar diretrizes'}</button></div>
          </form>
        </section>
        <section className="panel empresa-config-card"><header><Clock3 size={22} aria-hidden="true" /><div><h2>Prazos de SLA por prioridade</h2><p>Valores em minutos. Alterações não modificam os prazos dos chamados existentes; valem para novas aberturas e recálculos por mudança de prioridade.</p></div></header>
          {estado.politicas.map(p => {
            if (p.prioridade === 'MELHORIA') return <p className="empresa-sem-sla" key={p.prioridade}><strong>Melhoria</strong> · Sem SLA. Chamados sem prioridade definida também aguardam prazo.</p>;
            const valores = edicoes[p.prioridade] || p;
            return <form key={p.prioridade} className="empresa-sla-row" onSubmit={e => salvarSla(e, p)}>
              <div><strong>{nomes[p.prioridade]}</strong><small>{p.personalizada ? 'Personalizado' : 'Padrão do sistema'}</small></div>
              <label>Primeira resposta (min)<input type="number" required min={1} max={525600} step={1} aria-label={'Primeira resposta para ' + nomes[p.prioridade]} value={valores.minutosPrimeiraResposta ?? ''} disabled={!!ocupado} onChange={e => editar(p, 'minutosPrimeiraResposta', e.target.value)} /></label>
              <label>Resolução (min)<input type="number" required min={1} max={525600} step={1} aria-label={'Resolução para ' + nomes[p.prioridade]} value={valores.minutosResolucao ?? ''} disabled={!!ocupado} onChange={e => editar(p, 'minutosResolucao', e.target.value)} /></label>
              <div className="admin-acoes"><button className="primary-button" disabled={!!ocupado || !edicoes[p.prioridade]}>{ocupado === p.prioridade ? 'Salvando...' : 'Salvar SLA'}</button>
                {p.personalizada && <button type="button" className="secondary-button" disabled={!!ocupado} onClick={e => salvarSla(e, p, true)}>Usar padrão</button>}</div>
            </form>;
          })}
        </section>
      </>}
  </div>;
}
