package com.cobyte.api.config;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class DevTunnelAutenticacaoTest {
    private static final String OLLAMA = "https://teste-11434.brs.devtunnels.ms";

    @Test void ollamaEnviaTokenEPreservaNormalizacaoJson() {
        var builder = RestClient.builder();
        new OllamaClientConfig().ollamaRestClientCustomizer(OLLAMA, 2000, 55000, "token-sintetico")
                .customize(builder);
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(OLLAMA + "/api/chat"))
                .andExpect(header("X-Tunnel-Authorization", "tunnel token-sintetico"))
                .andExpect(header("Accept", "application/json"))
                .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_OCTET_STREAM));
        assertEquals(Boolean.TRUE, builder.build().post().uri(OLLAMA + "/api/chat")
                .retrieve().body(java.util.Map.class).get("ok"));
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({
        "https://outro-11434.brs.devtunnels.ms,token-sintetico",
        "http://teste-11434.brs.devtunnels.ms,token-sintetico",
        "https://teste-11434.brs.devtunnels.ms:444,token-sintetico",
        "https://teste-11434.brs.devtunnels.ms.exemplo.com,token-sintetico",
        "http://localhost:11434,token-sintetico",
        "https://teste-11434.brs.devtunnels.ms,''"
    })
    void naoEnviaTokenParaOutraOrigemOuSemCredencial(String destino, String token) {
        var builder = RestClient.builder().requestInterceptor(
                DevTunnelAutenticacao.interceptor(URI.create(OLLAMA), token));
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(destino + "/api/chat"))
                .andExpect(headerDoesNotExist("X-Tunnel-Authorization"))
                .andRespond(withSuccess("ok", MediaType.TEXT_PLAIN));
        builder.build().get().uri(destino + "/api/chat").retrieve().toBodilessEntity();
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({"http://teste-11434.brs.devtunnels.ms", "https://exemplo.com", "http://localhost:11434"})
    void naoAutenticaBaseQueNaoSejaTunnelHttps(String base) {
        var builder = RestClient.builder().requestInterceptor(
                DevTunnelAutenticacao.interceptor(URI.create(base), "token-sintetico"));
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(base + "/api/chat"))
                .andExpect(headerDoesNotExist("X-Tunnel-Authorization"))
                .andRespond(withSuccess());
        builder.build().get().uri(base + "/api/chat").retrieve().toBodilessEntity();
        server.verify();
    }

    @Test void rejeitaQuebraDeLinhaSemExporCredencial() {
        var erro = assertThrows(IllegalArgumentException.class,
                () -> DevTunnelAutenticacao.interceptor(URI.create(OLLAMA), "segredo\r\nInjetado: valor"));
        assertFalse(erro.getMessage().contains("segredo"));
    }

    @Test void tokenExpiradoNaoViraRespostaDeSucesso() {
        var builder = RestClient.builder();
        new OllamaClientConfig().ollamaRestClientCustomizer(OLLAMA, 2000, 55000, "token-sintetico")
                .customize(builder);
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(OLLAMA + "/api/chat"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.UNAUTHORIZED));
        assertThrows(org.springframework.web.client.HttpClientErrorException.Unauthorized.class,
                () -> builder.build().get().uri(OLLAMA + "/api/chat").retrieve().toBodilessEntity());
        server.verify();
    }
}
