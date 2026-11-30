package com.cobyte.api;

import com.cobyte.api.fixture.DiretrizesIaFixture;
import com.cobyte.api.model.entity.Empresa;
import com.cobyte.api.model.entity.Usuario;
import com.cobyte.api.model.enums.PerfilUsuario;
import com.cobyte.api.repository.EmpresaRepository;
import com.cobyte.api.repository.UsuarioRepository;
import com.cobyte.api.service.GeradorDiretrizesIaService;
import com.cobyte.api.service.TokenService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.ObjectMapper;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "cobyte.jwt.secret=chave-sintetica-exclusiva-de-testes-diretrizes",
    "spring.datasource.url=jdbc:h2:mem:diretrizes-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "cobyte.uploads.armazenamento=banco",
    "cobyte.ia.timeout-ms=2000"
})
@AutoConfigureMockMvc
class GeracaoDiretrizesEmpresaTest {
    private static final String ROTA = "/api/admin/empresa/instrucoes-ia/gerar";
    @Autowired MockMvc http;
    @Autowired UsuarioRepository usuarios;
    @Autowired EmpresaRepository empresas;
    @Autowired TokenService tokens;
    @Autowired ObjectMapper mapper;
    @MockitoBean ChatModel modelo;
    @MockitoSpyBean GeradorDiretrizesIaService gerador;

    @BeforeEach void limpar() {
        when(modelo.getOptions()).thenReturn(org.springframework.ai.ollama.api.OllamaChatOptions.builder().format("json").build());
        usuarios.deleteAll();
        empresas.deleteAll();
    }

    @Test void somenteAdminAtivoPodeGerar() throws Exception {
        var empresa = empresa("00000000000601");
        http.perform(post(ROTA).contentType("application/json").content(corpo("Loja com atendimento diário.")))
                .andExpect(status().isUnauthorized());
        for (var perfil : new PerfilUsuario[]{PerfilUsuario.CLIENTE, PerfilUsuario.SUPORTE, PerfilUsuario.SUPER_ADMIN}) {
            var u = usuario(perfil, perfil == PerfilUsuario.SUPER_ADMIN ? null : empresa);
            http.perform(post(ROTA).header("Authorization", bearer(u))
                    .contentType("application/json").content(corpo("Loja com atendimento diário.")))
                    .andExpect(status().isForbidden());
        }
        var pendente = usuario(PerfilUsuario.ADMIN, empresa);
        pendente.setAprovado(false); usuarios.saveAndFlush(pendente);
        http.perform(post(ROTA).header("Authorization", bearer(pendente)).contentType("application/json")
                .content(corpo("Loja com atendimento diário."))).andExpect(status().isForbidden());
        verify(modelo, never()).call(any(Prompt.class));
    }

    @Test void validaDescricaoObrigatoriaETamanhoAntesDeConsultarOllama() throws Exception {
        var admin = usuario(PerfilUsuario.ADMIN, empresa("00000000000602"));
        for (String entrada : List.of("{}", "{\"descricaoNegocio\":null}", corpo(""),
                corpo(" ".repeat(20)), corpo("a".repeat(9)), corpo("a".repeat(1001)))) {
            http.perform(post(ROTA).header("Authorization", bearer(admin)).contentType("application/json")
                    .content(entrada)).andExpect(status().isBadRequest());
        }
        verify(modelo, never()).call(any(Prompt.class));
    }

    @Test void geraForaDeTransacaoSemSalvarNemAceitarEmpresaExterna() throws Exception {
        var a = empresa("00000000000603");
        var b = empresa("00000000000604");
        var admin = usuario(PerfilUsuario.ADMIN, a);
        doAnswer(inv -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive(),
                    "A geração não deve manter a transação da configuração aberta");
            return inv.callRealMethod();
        }).when(gerador).gerar(anyString());
        when(modelo.call(any(Prompt.class))).thenAnswer(inv -> {
            assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
            return resposta(DiretrizesIaFixture.TEXTO);
        });
        String entrada = mapper.writeValueAsString(Map.of("descricaoNegocio",
                "Loja com vendas das 8h às 18h. Caixa e pagamento são essenciais.", "empresaId", b.getId()));
        http.perform(post(ROTA).header("Authorization", bearer(admin)).contentType("application/json").content(entrada))
                .andExpect(status().isOk()).andExpect(jsonPath("$.instrucoesIaGeradas").value(DiretrizesIaFixture.TEXTO));
        assertEquals("Diretrizes anteriores " + a.getCnpj(), empresas.findById(a.getId()).orElseThrow().getInstrucoesIa());
        assertEquals("Diretrizes anteriores " + b.getCnpj(), empresas.findById(b.getId()).orElseThrow().getInstrucoesIa());
        http.perform(put("/api/admin/empresa/instrucoes-ia").header("Authorization", bearer(admin))
                .contentType("application/json").content(mapper.writeValueAsString(Map.of("instrucoesIa", DiretrizesIaFixture.TEXTO))))
                .andExpect(status().isOk());
        assertEquals(DiretrizesIaFixture.TEXTO, empresas.findById(a.getId()).orElseThrow().getInstrucoesIa());
        assertEquals("Diretrizes anteriores " + b.getCnpj(), empresas.findById(b.getId()).orElseThrow().getInstrucoesIa());
    }

    @Test void indisponibilidadeRetorna503AmigavelEPreservaConfiguracao() throws Exception {
        var empresa = empresa("00000000000605");
        var admin = usuario(PerfilUsuario.ADMIN, empresa);
        when(modelo.call(any(Prompt.class))).thenThrow(new ResourceAccessException("Falha simulada"));
        http.perform(post(ROTA).header("Authorization", bearer(admin)).contentType("application/json")
                .content(corpo("Loja com vendas durante o dia."))).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.mensagem").value(containsString("IA não respondeu no momento")));
        assertEquals("Diretrizes anteriores " + empresa.getCnpj(),
                empresas.findById(empresa.getId()).orElseThrow().getInstrucoesIa());
    }

    @Test void textoIncompletoDoModeloRetorna503SemPersistir() throws Exception {
        var empresa = empresa("00000000000606");
        var admin = usuario(PerfilUsuario.ADMIN, empresa);
        when(modelo.call(any(Prompt.class))).thenReturn(resposta("Segmento: Loja. Sem os cinco níveis."));
        http.perform(post(ROTA).header("Authorization", bearer(admin)).contentType("application/json")
                .content(corpo("Loja com vendas durante o dia."))).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.mensagem").value(containsString("IA não respondeu no momento")));
        assertEquals("Diretrizes anteriores " + empresa.getCnpj(),
                empresas.findById(empresa.getId()).orElseThrow().getInstrucoesIa());
    }

    @Test void revalidaVinculoDepoisDaGeracao() throws Exception {
        var a = empresa("00000000000607");
        var b = empresa("00000000000608");
        var admin = usuario(PerfilUsuario.ADMIN, a);
        when(modelo.call(any(Prompt.class))).thenAnswer(inv -> {
            admin.setEmpresa(b);
            usuarios.saveAndFlush(admin);
            return resposta(DiretrizesIaFixture.TEXTO);
        });
        http.perform(post(ROTA).header("Authorization", bearer(admin)).contentType("application/json")
                .content(corpo("Loja com vendas durante o dia."))).andExpect(status().isForbidden());
        assertEquals("Diretrizes anteriores " + a.getCnpj(), empresas.findById(a.getId()).orElseThrow().getInstrucoesIa());
        assertEquals("Diretrizes anteriores " + b.getCnpj(), empresas.findById(b.getId()).orElseThrow().getInstrucoesIa());
    }

    @Test void timeoutRetorna503EPreservaAsDiretrizesSalvas() throws Exception {
        var empresa = empresa("00000000000610");
        var admin = usuario(PerfilUsuario.ADMIN, empresa);
        var interrompeu = new java.util.concurrent.CountDownLatch(1);
        when(modelo.call(any(Prompt.class))).thenAnswer(inv -> {
            try { new java.util.concurrent.CountDownLatch(1).await(); }
            catch (InterruptedException e) {
                interrompeu.countDown();
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
            return resposta(DiretrizesIaFixture.TEXTO);
        });
        http.perform(post(ROTA).header("Authorization", bearer(admin)).contentType("application/json")
                .content(corpo("Loja com vendas durante o dia."))).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.mensagem").value(containsString("IA não respondeu no momento")));
        assertTrue(interrompeu.await(1, java.util.concurrent.TimeUnit.SECONDS));
        assertEquals("Diretrizes anteriores " + empresa.getCnpj(),
                empresas.findById(empresa.getId()).orElseThrow().getInstrucoesIa());
    }

    @Test void empresaInativaNaoConsultaModelo() throws Exception {
        var empresa = empresa("00000000000609");
        empresa.setAtiva(false); empresas.saveAndFlush(empresa);
        var admin = usuario(PerfilUsuario.ADMIN, empresa);
        http.perform(post(ROTA).header("Authorization", bearer(admin)).contentType("application/json")
                .content(corpo("Loja com vendas durante o dia."))).andExpect(status().isConflict());
        verify(modelo, never()).call(any(Prompt.class));
    }

    private ChatResponse resposta(String texto) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(texto))));
    }
    private String corpo(String descricao) {
        return mapper.writeValueAsString(Map.of("descricaoNegocio", descricao));
    }
    private String bearer(Usuario u) { return "Bearer " + tokens.gerar(u).valor(); }
    private Empresa empresa(String cnpj) {
        return empresas.saveAndFlush(Empresa.builder().nome("Empresa teste").cnpj(cnpj)
                .instrucoesIa("Diretrizes anteriores " + cnpj).build());
    }
    private Usuario usuario(PerfilUsuario perfil, Empresa empresa) {
        return usuarios.saveAndFlush(Usuario.builder().nome(perfil.name()).email(perfil.name() + "@teste.invalid")
                .perfil(perfil).empresa(empresa).aprovado(true).senhaHash("valor-sintetico").build());
    }
}
