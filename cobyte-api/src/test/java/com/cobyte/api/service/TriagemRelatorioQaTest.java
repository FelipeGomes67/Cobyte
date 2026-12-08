package com.cobyte.api.service;

import com.cobyte.api.dto.ContextoTriagemEmpresa;
import com.cobyte.api.model.enums.CategoriaChamado;
import com.cobyte.api.model.enums.Prioridade;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TriagemRelatorioQaTest {
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "Diz que meu usuário está bloqueado por excesso de tentativas mas eu só tentei uma vez. Libera urgente.",
            "Minha conta foi bloqueada indevidamente.",
            "Meu login está temporariamente bloqueado."
    })
    void bloqueioDeContaCorrigeCategoriaFuncionalSemInventarUrgencia(String relato) {
        var resultado = classificar(relato, "ERRO_FUNCIONAL", "MEDIA", false);
        assertEquals(CategoriaChamado.ACESSO, resultado.categoria());
        assertEquals(Prioridade.MEDIA, resultado.prioridade());
        assertTrue(resultado.justificativa().contains("Revisão necessária"));
        assertFalse(resultado.foraDoEscopo());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "A cor do ícone ficou diferente, mas o botão continua funcionando normalmente.",
            "O título do relatório está desalinhado, mas os dados e a impressão estão corretos."
    })
    void defeitoApenasDeAparenciaRecebeCategoriaPropriaMesmoComRespostaFuncional(String relato) {
        var resultado = classificar(relato, "ERRO_FUNCIONAL", "ALTA", false);
        assertEquals(CategoriaChamado.DEFEITO_VISUAL, resultado.categoria());
        assertEquals(Prioridade.BAIXA, resultado.prioridade());
    }

    @Test void aceitaNovaCategoriaVisualDoModeloSemCairEmContingencia() {
        var resultado = classificar("A cor do ícone mudou, mas o botão continua funcionando normalmente.", "DEFEITO_VISUAL", "BAIXA", false);
        assertEquals(CategoriaChamado.DEFEITO_VISUAL, resultado.categoria());
        assertEquals(Prioridade.BAIXA, resultado.prioridade());
        assertTrue(resultado.justificativa().contains("[Enriquecida]"));
        assertFalse(resultado.justificativa().contains("Contingência"));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "O botão de assinar laudo sumiu da tela e não consigo concluir a assinatura.",
            "O sistema fecha sozinho ao abrir o antibiograma.",
            "O sistema trava quando abro o antibiograma."
    })
    void operacaoImpedidaNaoPodeSerClassificadaComoDefeitoVisual(String relato) {
        var resultado = classificar(relato, "DEFEITO_VISUAL", "MEDIA", false);
        assertEquals(CategoriaChamado.ERRO_FUNCIONAL, resultado.categoria());
        assertEquals(Prioridade.MEDIA, resultado.prioridade());
    }

    @Test void dadosIncorretosImpedemClassificacaoComoApenasVisual() {
        var resultado = classificar("O título do relatório está desalinhado e os dados incorretos, embora o botão continue funcionando normalmente.", "DEFEITO_VISUAL", "MEDIA", false);
        assertEquals(CategoriaChamado.ERRO_FUNCIONAL, resultado.categoria());
        assertEquals(Prioridade.MEDIA, resultado.prioridade());
    }

    private static final String MELHORIA = "QA Cobyte: gostaria de adicionar um filtro por data no relatório interno de treinamentos. O relatório funciona normalmente, sem falha ativa.";
    private static final String LENTIDAO = "QA Cobyte: o portal interno de RH está lento ao consultar férias, mas a consulta termina e consigo trabalhar normalmente. O atendimento aos clientes não foi afetado.";
    private static final String INDISPONIBILIDADE = "QA Cobyte: o aplicativo bancário e o PIX estão totalmente indisponíveis para todos os clientes. Ninguém consegue acessar ou efetuar pagamentos.";

    @Test void melhoriaNaoRecebeSlaDeBaixaMesmoQuandoModeloConfundePrioridade() {
        var resultado = classificar(MELHORIA, "MELHORIA", "BAIXA", true);
        assertEquals(CategoriaChamado.MELHORIA, resultado.categoria());
        assertEquals(Prioridade.MELHORIA, resultado.prioridade());
        assertTrue(resultado.justificativa().contains("sem SLA"));
    }

    @Test void lentidaoParcialNaoEViradaParaBaixa() {
        var resultado = classificar(LENTIDAO, "LENTIDAO", "BAIXA", false);
        assertEquals(CategoriaChamado.LENTIDAO, resultado.categoria());
        assertEquals(Prioridade.MEDIA, resultado.prioridade());
        assertTrue(resultado.justificativa().contains("Revisão necessária"));
    }

    @Test void indisponibilidadeTotalPreservaCriticidadeECorrigeCategoria() {
        var resultado = classificar(INDISPONIBILIDADE, "ERRO_FUNCIONAL", "CRITICA", false);
        assertEquals(CategoriaChamado.INDISPONIBILIDADE, resultado.categoria());
        assertEquals(Prioridade.CRITICA, resultado.prioridade());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "O aplicativo não está totalmente indisponível, apenas lento ao consultar férias.",
            "O portal não ficou completamente indisponível, apenas lento ao consultar férias.",
            "O sistema ficou lento, mas não houve parada total."
    })
    void negacaoDeIndisponibilidadeNaoInventaParalisacaoGeral(String relato) {
        var resultado = classificar(relato, "LENTIDAO", "BAIXA", false);
        assertEquals(CategoriaChamado.LENTIDAO, resultado.categoria());
        assertEquals(Prioridade.MEDIA, resultado.prioridade());
    }

    @Test void relatoGenericoNaoRecebeCategoriaInventada() {
        var resultado = classificar("QA Cobyte: deu problema aqui.", "ERRO_FUNCIONAL", null, true);
        assertNull(resultado.categoria());
        assertNull(resultado.prioridade());
        assertTrue(resultado.justificativa().contains("Revisão necessária"));
        assertFalse(resultado.foraDoEscopo());
    }

    @Test void informacaoParcialDeAcessoContinuaAproveitavel() {
        var resultado = classificar("Minha senha está inválida apenas para mim, os colegas conseguem acessar.", "ACESSO", null, true);
        assertEquals(CategoriaChamado.ACESSO, resultado.categoria());
        assertEquals(Prioridade.MEDIA, resultado.prioridade());
    }

    @Test void negacaoDeFalhaNaoInventaIncidenteNaContingencia() {
        var servico = new ClassificadorIaService(ChatClient.builder(prompt -> { throw new IllegalStateException(); }), new ObjectMapper(), 5000, 768);
        try {
            var resultado = servico.classificar("", MELHORIA).orElseThrow();
            assertEquals(CategoriaChamado.MELHORIA, resultado.categoria());
            assertEquals(Prioridade.MELHORIA, resultado.prioridade());
        } finally { servico.encerrar(); }
    }

    @Test void pedidoDeRecursoComIncidenteRealNaoRebaixaCriticidade() {
        var resultado = classificar("Gostaria de adicionar um filtro, mas o sistema inteiro caiu e ninguém consegue acessar.", "MELHORIA", "BAIXA", false);
        assertEquals(CategoriaChamado.INDISPONIBILIDADE, resultado.categoria());
        assertEquals(Prioridade.CRITICA, resultado.prioridade());
    }

    @Test void falhaDoModeloExplicaContingenciaSemCancelarPorSuposicaoDoSetor() {
        var servico = new ClassificadorIaService(ChatClient.builder(prompt -> { throw new IllegalStateException("dado interno que nao deve vazar"); }), new ObjectMapper(), 5000, 768);
        try {
            var resultado = servico.classificar("", "O sistema de controle do oleoduto submarino apresentou falha de comunicação na refinaria.",
                    new ContextoTriagemEmpresa(1L, "Banco", "Segmento bancário; transferências e pagamentos.")).orElseThrow();
            assertFalse(resultado.foraDoEscopo());
            assertTrue(resultado.justificativa().contains("Contingência:"));
            assertFalse(resultado.justificativa().contains("dado interno"));
        } finally { servico.encerrar(); }
    }

    @Test void jsonInvalidoRegistraCausaSemExporRespostaBruta() {
        var resposta = new ChatResponse(List.of(new Generation(new AssistantMessage("resposta invalida e confidencial"))));
        var servico = new ClassificadorIaService(ChatClient.builder(prompt -> resposta), new ObjectMapper(), 5000, 768);
        try {
            var resultado = servico.classificar("", "Erro ao salvar arquivo").orElseThrow();
            assertTrue(resultado.justificativa().contains("Contingência: resposta inválida da IA"));
            assertFalse(resultado.justificativa().contains("confidencial"));
        } finally { servico.encerrar(); }
    }

    private com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse classificar(String relato, String categoria, String prioridade, boolean insuficiente) {
        String json = """
                {"informacoesInsuficientes":%s,"informacoesFaltantes":"Confirmar detalhes ainda desconhecidos.",
                 "foraDoEscopo":false,"motivoCancelamento":"","categoriaGeradaIa":"%s","prioridadeGeradaIa":%s,
                 "tituloGeradoIa":"Solicitação técnica em análise pelo suporte",
                 "resumoTecnicoIa":{"sintomaObservado":"Sintoma descrito pelo solicitante.","impactoOperacional":"Impacto ainda em análise pela equipe."},
                 "justificativaIa":"Classificação sugerida para o relato informado."}
                """.formatted(insuficiente, categoria, prioridade == null ? "null" : "\"" + prioridade + "\"");
        var resposta = new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
        var servico = new ClassificadorIaService(ChatClient.builder(prompt -> resposta), new ObjectMapper(), 5000, 768);
        try { return servico.classificar("", relato).orElseThrow(); }
        finally { servico.encerrar(); }
    }
}
