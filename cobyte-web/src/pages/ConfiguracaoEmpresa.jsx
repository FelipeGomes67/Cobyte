import { useEffect, useRef, useState } from 'react';
import { ClipboardList, Clock3, LoaderCircle, Save, Sparkles } from 'lucide-react';
import { useAutenticacao } from '../hooks/useAuth';
import EstadoConteudo from '../components/common/EstadoConteudo';
import { LIMITES_CAMPOS_DIRETRIZES_IA } from '../utils/diretrizesIaTemplate';
import { ASSISTENTE_VAZIO, salvarAssistenteEGerarDiretrizes } from '../utils/dadosAssistenteEmpresa';
import { obterConfiguracaoEmpresa, gerarInstrucoesEmpresa, salvarInstrucoesEmpresa, salvarDadosAssistente, salvarPoliticaSla, restaurarPoliticaSla } from '../services/empresaService';
import '../css/Administracao.css';
import '../css/ConfiguracaoEmpresa.css';

const ramos = ['Financeiro / Bancário', 'Saúde / Hospitalar', 'Varejo / E-commerce', 'Indústria / Logística', 'Educação', 'Tecnologia / SaaS', 'Serviços Corporativos', 'Outro'];
const regimes = ['Horário comercial', 'Turnos estendidos', 'Operação contínua 24/7', 'Híbrido — digital 24/7 e físico comercial'];
const nomes = { CRITICA: 'Crítica', ALTA: 'Alta', MEDIA: 'Média', BAIXA: 'Baixa', MELHORIA: 'Melhoria' };
export default function ConfiguracaoEmpresa() {
  const { usuario } = useAutenticacao();
  const [estado, setEstado] = useState({ carregando: true, erro: '', politicas: [] });
  const [tentativa, setTentativa] = useState(0);
  const [instrucoes, setInstrucoes] = useState('');
  const [salvas, setSalvas] = useState('');
  const [descricaoNegocio, setDescricaoNegocio] = useState('');
  const [camposAssistente, setCamposAssistente] = useState(ASSISTENTE_VAZIO);
  const [assistenteSalvo, setAssistenteSalvo] = useState(ASSISTENTE_VAZIO);
  const assistenteAlterado = JSON.stringify(camposAssistente) !== JSON.stringify(assistenteSalvo);
  const [edicoes, setEdicoes] = useState({});
  const [errosSla, setErrosSla] = useState({});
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
        setCamposAssistente(dados.assistente); setAssistenteSalvo(dados.assistente);
      }
    }).catch(falha => {
      if (!controle.signal.aborted) setEstado({ carregando: false, erro: falha.message, politicas: [] });
    });
    return () => { controle.abort(); controleGeracao.current?.abort(); };
  }, [tentativa]);
  function focarInicioDasDiretrizes() {
    requestAnimationFrame(() => {
      const campo = campoInstrucoes.current;
      if (!campo) return;
      campo.focus();
      campo.setSelectionRange(0, 0);
      campo.scrollTop = 0;
    });
  }
  function alterarCampoAssistente(campo, valor) {
    setCamposAssistente(anteriores => ({ ...anteriores, [campo]: valor }));
  }

  async function guardarAssistente() {
    if (emCurso.current || !assistenteAlterado) return;
    emCurso.current = true; setOcupado('assistente'); setErro(''); setAviso('');
    try {
      const salvos = await salvarDadosAssistente(camposAssistente);
      setCamposAssistente(salvos); setAssistenteSalvo(salvos);
      setAviso('Dados do assistente salvos para futuras edições. Para atualizar a triagem, gere um rascunho, revise e salve as diretrizes.');
    } catch (falha) { setErro(falha.message || 'Não foi possível salvar os dados do assistente.'); }
    finally { emCurso.current = false; setOcupado(''); }
  }
  async function gerarComAssistente(evento) {
    evento.preventDefault();
    if (emCurso.current) return;
    emCurso.current = true; setOcupado('geracao-assistente'); setErro(''); setAviso('');
    try {
      const { salvos, texto } = await salvarAssistenteEGerarDiretrizes(camposAssistente, salvarDadosAssistente);
      setCamposAssistente(salvos); setAssistenteSalvo(salvos);
      setInstrucoes(texto);
      setAviso('Dados do assistente salvos e rascunho criado. Revise o texto e clique em Salvar diretrizes para aplicar.');
      focarInicioDasDiretrizes();
    } catch (falha) {
      setErro(falha.message || 'Não foi possível salvar os dados do assistente e gerar as diretrizes.');
    } finally {
      emCurso.current = false; setOcupado('');
    }
  }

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
      focarInicioDasDiretrizes();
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
    setErrosSla(prev => ({ ...prev, [politica.prioridade]: '' }));
    setEdicoes(prev => ({ ...prev, [politica.prioridade]: { ...(prev[politica.prioridade] || politica), [campo]: valor } }));
  }
  async function salvarSla(evento, politica, restaurar = false) {
    evento.preventDefault();
    if (emCurso.current) return;
    const dados = edicoes[politica.prioridade] || politica;
    const primeira = Number(dados.minutosPrimeiraResposta), resolucao = Number(dados.minutosResolucao);
    setErro(''); setAviso('');
    setErrosSla(prev => ({ ...prev, [politica.prioridade]: '' }));
    if (!restaurar && (!Number.isInteger(primeira) || !Number.isInteger(resolucao) || primeira < 1
      || resolucao > 525600 || primeira > resolucao)) {
      setErrosSla(prev => ({ ...prev, [politica.prioridade]: 'Informe prazos inteiros de 1 a 525600 minutos. A primeira resposta não pode superar a resolução.' }));
      return;
    }
    emCurso.current = true; setOcupado(politica.prioridade);
    try {
      const atual = restaurar ? await restaurarPoliticaSla(politica.prioridade) : await salvarPoliticaSla(politica.prioridade,
        { minutosPrimeiraResposta: primeira, minutosResolucao: resolucao });
      setEstado(prev => ({ ...prev, politicas: prev.politicas.map(p => p.prioridade === atual.prioridade ? atual : p) }));
      setEdicoes(prev => { const copia = { ...prev }; delete copia[politica.prioridade]; return copia; });
      setAviso('SLA de prioridade ' + nomes[politica.prioridade].toLowerCase() + (restaurar ? ' restaurado para o padrão.' : ' salvo.'));
    } catch (falha) { setErrosSla(prev => ({ ...prev, [politica.prioridade]: falha.message || 'Não foi possível atualizar este SLA. Tente novamente.' })); }
    finally { emCurso.current = false; setOcupado(''); }
  }
  return <div className="admin-page empresa-config-page">
    <div className="page-heading"><div><div className="eyebrow">{usuario.empresaNome || 'Sua empresa'}</div>
      <h1>Configurações da empresa</h1><p>Ajuste as diretrizes de triagem e os prazos do atendimento da sua equipe.</p></div></div>
    {estado.carregando ? <EstadoConteudo tipo="carregando" variante="formulario" mensagem="Carregando configurações..." />
      : estado.erro ? <EstadoConteudo tipo="erro" mensagem={estado.erro} onTentar={() => { setEstado(prev => ({ ...prev, carregando: true })); setTentativa(v => v + 1); }} />
      : <>
        {aviso && <div className="admin-aviso" role="status">{aviso}</div>}
        {erro && <div className="admin-aviso admin-erro" role="alert">{erro}</div>}
        <section className="panel empresa-config-card"><header><Sparkles size={22} aria-hidden="true" /><div><h2>Diretrizes da triagem por IA</h2><p>Descreva o segmento, os processos essenciais e o impacto de suas falhas. A IA considera esse contexto junto ao relato, sem presumir incidentes.</p></div></header>
          <form className="empresa-assistente" onSubmit={gerarComAssistente} aria-busy={ocupado === 'geracao-assistente'} aria-labelledby="assistente-diretrizes-titulo">
            <div className="empresa-assistente-heading"><ClipboardList size={21} aria-hidden="true" /><div>
              <h3 id="assistente-diretrizes-titulo">Assistente de Preenchimento</h3>
              <p>Guarde os dados da operação para retomar e detalhar depois. Ramo e sistemas essenciais são obrigatórios para gerar diretrizes.</p>
            </div></div>
            <div className="empresa-assistente-grid">
              <div className="empresa-assistente-campo">
                <label htmlFor="assistente-ramo">Ramo de atuação
                  <select id="assistente-ramo" required value={camposAssistente.ramo} disabled={!!ocupado}
                    onChange={e => alterarCampoAssistente('ramo', e.target.value)}>
                    <option value="">Selecione o ramo</option>
                    {camposAssistente.ramo && !ramos.includes(camposAssistente.ramo) && <option value={camposAssistente.ramo}>{camposAssistente.ramo}</option>}
                    {ramos.map(ramo => <option key={ramo} value={ramo}>{ramo}</option>)}
                  </select>
                </label>
                {camposAssistente.ramo === 'Outro' && <label htmlFor="assistente-outro-ramo">Qual é o ramo da empresa?
                  <input id="assistente-outro-ramo" required maxLength={LIMITES_CAMPOS_DIRETRIZES_IA.ramo}
                    value={camposAssistente.ramoOutro} disabled={!!ocupado}
                    onChange={e => alterarCampoAssistente('ramoOutro', e.target.value)} placeholder="Informe o setor de atuação" />
                </label>}
              </div>
              <label htmlFor="assistente-regime">Regime de funcionamento
                <select id="assistente-regime" value={camposAssistente.regimeOperacao} disabled={!!ocupado}
                  onChange={e => alterarCampoAssistente('regimeOperacao', e.target.value)}>
                  <option value="">Selecione o regime</option>
                  {camposAssistente.regimeOperacao && !regimes.includes(camposAssistente.regimeOperacao) && <option value={camposAssistente.regimeOperacao}>{camposAssistente.regimeOperacao}</option>}
                  {regimes.map(regime => <option key={regime} value={regime}>{regime}</option>)}
                </select>
              </label>
              <label htmlFor="assistente-essenciais" className="empresa-assistente-largura-total">Processos e sistemas essenciais (param a operação)
                <textarea id="assistente-essenciais" rows={3} required maxLength={LIMITES_CAMPOS_DIRETRIZES_IA.sistemasCriticos}
                  value={camposAssistente.sistemasCriticos} disabled={!!ocupado}
                  onChange={e => alterarCampoAssistente('sistemasCriticos', e.target.value)}
                  placeholder="Liste os processos que não podem parar e os sistemas que os sustentam, como atendimento, vendas, pagamentos ou produção." />
                <small>{camposAssistente.sistemasCriticos.length}/{LIMITES_CAMPOS_DIRETRIZES_IA.sistemasCriticos} caracteres</small>
              </label>
              <label htmlFor="assistente-internos" className="empresa-assistente-largura-total">Sistemas administrativos / internos (não param o atendimento)
                <input id="assistente-internos" maxLength={LIMITES_CAMPOS_DIRETRIZES_IA.sistemasInternos}
                  value={camposAssistente.sistemasInternos} disabled={!!ocupado}
                  onChange={e => alterarCampoAssistente('sistemasInternos', e.target.value)}
                  placeholder="Ex.: intranet, controle de férias ou relatórios internos com alternativa disponível." />
              </label>
              <label htmlFor="assistente-adicionais" className="empresa-assistente-largura-total">Informações adicionais e particularidades da empresa
                <textarea id="assistente-adicionais" rows={3} maxLength={LIMITES_CAMPOS_DIRETRIZES_IA.informacoesAdicionais}
                  value={camposAssistente.informacoesAdicionais} disabled={!!ocupado}
                  onChange={e => alterarCampoAssistente('informacoesAdicionais', e.target.value)}
                  placeholder="Opcional: períodos de fechamento, sazonalidade, unidades com atendimento contínuo ou outras regras da operação." />
                <small>{camposAssistente.informacoesAdicionais.length}/{LIMITES_CAMPOS_DIRETRIZES_IA.informacoesAdicionais} caracteres · Opcional</small>
              </label>
            </div>
            <div className="empresa-form-footer">
              <small>Ao gerar diretrizes, os dados do assistente são salvos automaticamente. Revise o rascunho e clique em Salvar diretrizes para aplicar.</small>
              <button type="button" className="primary-button admin-editar" disabled={!!ocupado || !assistenteAlterado} onClick={guardarAssistente}>
                <Save size={17} aria-hidden="true" />{ocupado === 'assistente' ? 'Salvando dados...' : 'Salvar dados do assistente'}
              </button>
              <button type="submit" className="secondary-button admin-editar" disabled={!!ocupado}>
                {ocupado === 'geracao-assistente' ? <LoaderCircle size={17} className="empresa-gerador-spinner" aria-hidden="true" /> : <ClipboardList size={17} aria-hidden="true" />}
                {ocupado === 'geracao-assistente' ? 'Salvando dados e gerando...' : 'Gerar diretrizes a partir dos campos'}
              </button>
            </div>
          </form>
          <details className="empresa-geracao-opcional">
            <summary><Sparkles size={17} aria-hidden="true" />Gerar com IA a partir de texto livre</summary>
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
          </details>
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
            const idErro = 'erro-sla-' + p.prioridade;
            return <form key={p.prioridade} className="empresa-sla-row" aria-label={'SLA de prioridade ' + nomes[p.prioridade]} noValidate onSubmit={e => salvarSla(e, p)}>
              <div><strong>{nomes[p.prioridade]}</strong><small>{p.personalizada ? 'Personalizado' : 'Padrão do sistema'}</small></div>
              <label>Primeira resposta (min)<input type="number" required min={1} max={525600} step={1} aria-label={'Primeira resposta para ' + nomes[p.prioridade]} aria-describedby={errosSla[p.prioridade] ? idErro : undefined} value={valores.minutosPrimeiraResposta ?? ''} disabled={!!ocupado} onChange={e => editar(p, 'minutosPrimeiraResposta', e.target.value)} /></label>
              <label>Resolução (min)<input type="number" required min={1} max={525600} step={1} aria-label={'Resolução para ' + nomes[p.prioridade]} aria-describedby={errosSla[p.prioridade] ? idErro : undefined} value={valores.minutosResolucao ?? ''} disabled={!!ocupado} onChange={e => editar(p, 'minutosResolucao', e.target.value)} /></label>
              <div className="admin-acoes"><button className="primary-button" disabled={!!ocupado || !edicoes[p.prioridade]}>{ocupado === p.prioridade ? 'Salvando...' : 'Salvar SLA'}</button>
                {p.personalizada && <button type="button" className="secondary-button" disabled={!!ocupado} onClick={e => salvarSla(e, p, true)}>Usar padrão</button>}</div>
              {errosSla[p.prioridade] && <p className="empresa-sla-erro" id={idErro} role="alert">{errosSla[p.prioridade]}</p>}
            </form>;
          })}
        </section>
      </>}
  </div>;
}
