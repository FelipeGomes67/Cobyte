package com.cobyte.api.service;

import com.cobyte.api.model.enums.CategoriaChamado;
import com.cobyte.api.model.enums.Prioridade;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassificadorIaServiceTest {
    @ParameterizedTest
    @CsvSource(value = {
            "67, 67",
            "123, 456",
            "!!!, ???",
            "67, 🔧",
            "SEM_TITULO, 67"
    }, nullValues = "SEM_TITULO")
    void cancelaRelatoSemConteudoDescritivoSemConsultarModelo(String titulo, String descricao) {
        var chamadas = new AtomicInteger();
        var classificador = new ClassificadorIaService(ChatClient.builder(prompt -> {
            chamadas.incrementAndGet();
            throw new IllegalStateException("Modelo indisponível");
        }), new ObjectMapper(), 5000, 768);
        try {
            var resultado = classificador.classificar(titulo, descricao).orElseThrow();
            assertTrue(resultado.foraDoEscopo());
            assertTrue(resultado.motivoCancelamento().contains("apenas números ou símbolos"));
            assertNull(resultado.categoria());
            assertNull(resultado.prioridade());
            assertEquals(0, chamadas.get());
        } finally { classificador.encerrar(); }
    }

    @Test
    void contingenciaTambemCancelaRelatoSemConteudoDescritivo() {
        var classificador = new ClassificadorIaService(ChatClient.builder(prompt -> {
            throw new IllegalStateException("Modelo indisponível");
        }), new ObjectMapper(), 5000, 768);
        try {
            var resultado = classificador.emergencia("67", "67", "tempo limite da IA");
            assertTrue(resultado.foraDoEscopo());
            assertNull(resultado.categoria());
            assertNull(resultado.prioridade());
            assertTrue(resultado.motivoCancelamento().length() >= 10);
        } finally { classificador.encerrar(); }
    }

    @Test
    void pedidoDePersonalizacaoNaoViraDefeitoVisual() {
        String json = """
                {"foraDoEscopo":false,"informacoesInsuficientes":false,"informacoesFaltantes":"","motivoCancelamento":"",
                 "categoriaGeradaIa":"MELHORIA","prioridadeGeradaIa":"MELHORIA",
                 "tituloGeradoIa":"Personalização opcional das cores dos ícones",
                 "resumoTecnicoIa":{"sintomaObservado":"Usuário solicita escolher a cor do ícone.",
                    "impactoOperacional":"O botão continua funcionando normalmente."},
                 "justificativaIa":"Pedido de personalização sem defeito atual."}
                """;
        var resposta = new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
        var classificador = new ClassificadorIaService(ChatClient.builder(prompt -> resposta), new ObjectMapper(), 5000, 768);
        try {
            var resultado = classificador.classificar("", "Gostaria de poder escolher a cor do ícone; o botão continua funcionando normalmente.").orElseThrow();
            assertEquals(CategoriaChamado.MELHORIA, resultado.categoria());
            assertEquals(Prioridade.MELHORIA, resultado.prioridade());
        } finally { classificador.encerrar(); }
    }

    @ParameterizedTest
    @CsvSource({
            "A cor do ícone ficou diferente; o botão continua funcionando., BAIXA",
            "A cor do ícone mudou; o botão funciona normalmente mas não consigo concluir a operação essencial., ALTA",
            "A cor do ícone mudou; o botão funciona normalmente mas o sistema inteiro caiu., CRITICA"
    })
    void validaCoerenciaSemRebaixarRelatosComBloqueio(String relato, Prioridade esperada) {
        String json = """
                {"foraDoEscopo":false,"informacoesInsuficientes":false,"informacoesFaltantes":"","motivoCancelamento":"",
                 "categoriaGeradaIa":"ERRO_FUNCIONAL","prioridadeGeradaIa":"ALTA",
                 "tituloGeradoIa":"Alteração inesperada na aparência do ícone",
                 "resumoTecnicoIa":{"sintomaObservado":"A cor do ícone foi alterada.",
                    "impactoOperacional":"O botão continua funcionando normalmente."},
                 "justificativaIa":"Pode ser considerado uma melhoria para a estética do sistema."}
                """;
        var resposta = new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
        var classificador = new ClassificadorIaService(ChatClient.builder(prompt -> resposta), new ObjectMapper(), 5000, 768);
        try {
            var resultado = classificador.classificar("", relato).orElseThrow();
            assertEquals(esperada, resultado.prioridade());
            if (esperada == Prioridade.BAIXA) {
                assertEquals(CategoriaChamado.DEFEITO_VISUAL, resultado.categoria());
                assertTrue(resultado.justificativa().contains("[Revisão necessária]"));
                assertFalse(resultado.justificativa().contains("melhoria para a estética"));
                assertTrue(resultado.resumoTecnicoIa().impactoOperacional().contains("Funcionamento preservado"));
            }
        } finally { classificador.encerrar(); }
    }

    @ParameterizedTest
    @CsvSource(nullValues = "INDEFINIDA", value = {
            "O sistema inteiro caiu e nenhum usuário consegue acessar, INDISPONIBILIDADE, CRITICA",
            "Não consigo concluir a operação essencial nesta tela, ERRO_FUNCIONAL, ALTA",
            "O token expirado impede meu acesso ao portal, ACESSO, MEDIA",
            "Minha senha aparece como inválida apenas para mim e os colegas conseguem acessar, ACESSO, MEDIA",
            "A tela está lenta mas conclui a consulta, LENTIDAO, MEDIA",
            "O PDF tem erro de alinhamento na quebra de página, DEFEITO_VISUAL, BAIXA",
            "A cor do ícone ficou diferente; o botão continua funcionando., DEFEITO_VISUAL, BAIXA",
            "O título do relatório está desalinhado mas os dados e a impressão estão corretos, DEFEITO_VISUAL, BAIXA",
            "Diz que meu usuário está bloqueado por excesso de tentativas mas eu só tentei uma vez. Libera urgente., ACESSO, MEDIA",
            "Minha conta foi bloqueada indevidamente, ACESSO, MEDIA",
            "Bloquearam meu login após tentativas de autenticação, ACESSO, MEDIA",
            "Meu usuário não está bloqueado mas dá erro ao salvar o registro, ERRO_FUNCIONAL, INDEFINIDA",
            "O sistema fecha sozinho ao abrir o antibiograma, ERRO_FUNCIONAL, INDEFINIDA",
            "O título do relatório está desalinhado e os dados incorretos, ERRO_FUNCIONAL, INDEFINIDA",
            "A cor do ícone mudou mas não consigo concluir a operação essencial, ERRO_FUNCIONAL, ALTA",
            "A cor do ícone mudou e o sistema inteiro caiu, INDISPONIBILIDADE, CRITICA",
            "Como faço para usar esta funcionalidade?, DUVIDA, INDEFINIDA",
            "Solicitação de inclusão de um atalho para concluir um processo, MELHORIA, MELHORIA",
            "Urgente: erro no sistema, ERRO_FUNCIONAL, INDEFINIDA",
            "O botão de assinar laudo simplesmente sumiu da tela. Preciso liberar o paciente da UTI urgente, ERRO_FUNCIONAL, INDEFINIDA",
            "O botão de assinar laudo sumiu da tela e não consigo concluir a assinatura, ERRO_FUNCIONAL, INDEFINIDA",
            "Preciso de ajuda sem outros detalhes, INDEFINIDA, INDEFINIDA",
            "Erro 67 ao salvar prescrição, ERRO_FUNCIONAL, INDEFINIDA",
            "Erro 500, ERRO_FUNCIONAL, INDEFINIDA",
            "Como usar esta função?, DUVIDA, INDEFINIDA",
            "Não consigo concluir o pagamento. A operação essencial está bloqueada, ERRO_FUNCIONAL, ALTA",
            "O botão de concluir venda sumiu e o processo essencial está bloqueado, ERRO_FUNCIONAL, ALTA",
            "Não consigo salvar registro e a atividade essencial está bloqueada, ERRO_FUNCIONAL, ALTA",
            "Urgente: erro ao salvar prescrição, ERRO_FUNCIONAL, INDEFINIDA",
            "Erro no laudo da UTI, ERRO_FUNCIONAL, INDEFINIDA",
            "O serviço inteiro está fora do ar, INDISPONIBILIDADE, CRITICA",
            "Falha na impressora sem detalhes adicionais, ERRO_FUNCIONAL, INDEFINIDA"
    })
    void classificaPeloImpactoInformado(String descricao, CategoriaChamado categoria, Prioridade prioridade) {
        var classificador = new ClassificadorIaService(ChatClient.builder(prompt -> {
            throw new IllegalStateException("Modelo indisponível");
        }), new ObjectMapper(), 5000, 768);
        try {
            var resultado = classificador.classificar("", descricao).orElseThrow();
            assertEquals(categoria, resultado.categoria());
            assertEquals(prioridade, resultado.prioridade());
            assertFalse(resultado.foraDoEscopo());
        } finally {
            classificador.encerrar();
        }
    }

    @Test
    void preservaEvidenciaDeAcessoQuandoModeloDeixaCamposNulos() {
        String json = """
                {"foraDoEscopo":false,"categoriaGeradaIa":null,"prioridadeGeradaIa":null,
                 "informacoesInsuficientes":true,"justificativaIa":"Alcance a confirmar."}
                """;
        var resposta = new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
        var classificador = new ClassificadorIaService(ChatClient.builder(prompt -> resposta),
                new ObjectMapper(), 5000, 768);
        try {
            var resultado = classificador.classificar("Acesso",
                    "Minha senha aparece como inválida apenas para mim. Os colegas conseguem acessar normalmente.").orElseThrow();
            assertEquals(CategoriaChamado.ACESSO, resultado.categoria());
            assertEquals(Prioridade.MEDIA, resultado.prioridade());
            assertTrue(resultado.justificativa().contains("[Revisão necessária]"));
            assertFalse(resultado.foraDoEscopo());
        } finally {
            classificador.encerrar();
        }
    }

    @Test
    void encaminhaClassificacaoCorrigidaParaRevisaoSemRepetirJustificativaContraditoria() {
        String json = """
                {
                  "informacoesInsuficientes": false,
                  "informacoesFaltantes": "",
                  "motivoCancelamento": "",
                  "foraDoEscopo": false,
                  "categoriaGeradaIa": "DUVIDA",
                  "prioridadeGeradaIa": "MEDIA",
                  "tituloGeradoIa": "Falha ao concluir operação essencial",
                  "resumoTecnicoIa": {
                    "sintomaObservado": "A operação essencial está bloqueada.",
                    "impactoOperacional": "O solicitante está impedido de concluir a operação essencial."
                  },
                  "justificativaIa": "A operação funciona normalmente."
                }
                """;
        var respostaModelo = new ChatResponse(List.of(new Generation(new AssistantMessage(json))));
        var classificador = new ClassificadorIaService(
                ChatClient.builder(prompt -> respostaModelo), new ObjectMapper(), 5000, 768);
        try {
            var resultado = classificador.classificar("Operação bloqueada", "Não consigo concluir a operação essencial").orElseThrow();
            assertEquals(CategoriaChamado.ERRO_FUNCIONAL, resultado.categoria());
            assertEquals(Prioridade.ALTA, resultado.prioridade());
            assertTrue(resultado.justificativa().contains("[Revisão necessária]"));
            assertFalse(resultado.justificativa().contains("funciona normalmente"));
            assertEquals("Falha ao concluir operação essencial", resultado.tituloGeradoIa());
        } finally {
            classificador.encerrar();
        }
    }
}
