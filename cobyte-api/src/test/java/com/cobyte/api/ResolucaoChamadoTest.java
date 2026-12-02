package com.cobyte.api;

import com.cobyte.api.model.entity.*;
import com.cobyte.api.model.enums.*;
import com.cobyte.api.repository.*;
import com.cobyte.api.service.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "cobyte.jwt.secret=chave-sintetica-exclusiva-testes-resolucao",
    "spring.datasource.url=jdbc:h2:mem:resolucao-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop", "cobyte.uploads.armazenamento=banco"
})
@AutoConfigureMockMvc @Transactional
class ResolucaoChamadoTest {
    @Autowired MockMvc http;
    @Autowired EmpresaRepository empresas;
    @Autowired UsuarioRepository usuarios;
    @Autowired ChamadoRepository chamados;
    @Autowired AnexoRepository anexos;
    @Autowired EvidenciaResolucaoRepository resolucoes;
    @Autowired MensagemRepository mensagens;
    @Autowired RegistroAuditoriaRepository auditoria;
    @Autowired ArquivoCompartilhadoRepository arquivos;
    @Autowired TokenService tokens;
    @Autowired ObjectMapper json;
    @Autowired EntityManager em;
    @Autowired org.springframework.transaction.PlatformTransactionManager transacoes;
    @MockitoBean ClassificadorIaService classificador;
    @MockitoBean TranscricaoService transcricao;

    @Test void resolverExigeTextoEArquivoNovoERejeitaMudancaDiretaDeStatus() throws Exception {
        var f = cenario();
        http.perform(patch(rota(f)+"/status").header("Authorization", bearer(f.tecnico())).contentType("application/json")
                .content("{\"novoStatus\":\"RESOLVIDO\"}"))
                .andExpect(status().isBadRequest());
        http.perform(multipart(rota(f)+"/resolver").file(dados("Solução verificada no sistema"))
                .header("Authorization", bearer(f.tecnico()))).andExpect(status().isBadRequest());
        http.perform(multipart(rota(f)+"/resolver").file(dados("          ")).file(png("arquivos"))
                .header("Authorization", bearer(f.tecnico()))).andExpect(status().isBadRequest());
        http.perform(multipart(rota(f)+"/resolver").file(png("arquivos"))
                .header("Authorization", bearer(f.tecnico()))).andExpect(status().isBadRequest());
        assertEquals(StatusChamado.EM_ATENDIMENTO, f.chamado().getStatus());
        assertEquals(0, resolucoes.count());
    }

    @Test void evidenciaSalvaTecnicoDataArquivosEAuditoriaEPermiteDownloadAutorizado() throws Exception {
        var f = cenario();
        http.perform(multipart(rota(f)+"/resolver").file(dados("Reconfigurado o acesso e validado com o cliente.")).file(png("arquivos"))
                .header("Authorization", bearer(f.tecnico())))
                .andExpect(status().isOk()).andExpect(jsonPath("status").value("RESOLVIDO")).andExpect(jsonPath("resolvidoEm").exists());
        em.flush(); em.clear();
        var c = chamados.findById(f.chamado().getId()).orElseThrow();
        assertEquals(StatusChamado.RESOLVIDO, c.getStatus());
        assertNotNull(c.getResolvidoEm());
        http.perform(get(rota(f)+"/resolucoes").header("Authorization", bearer(f.admin())))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(1))
                .andExpect(jsonPath("content[0].descricao").value("Reconfigurado o acesso e validado com o cliente."))
                .andExpect(jsonPath("content[0].tecnicoId").value(f.tecnico().getId())).andExpect(jsonPath("content[0].registradoEm").exists())
                .andExpect(jsonPath("content[0].anexos.length()").value(1));
        var anexo = anexos.findByChamadoIdOrderByEnviadoEmAscIdAsc(c.getId()).get(0);
        for (var u : List.of(f.admin(), f.cliente(), f.tecnico())) {
            http.perform(get("/api/chamados/anexos/"+anexo.getId()+"/download").header("Authorization", bearer(u)))
                    .andExpect(status().isOk()).andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")));
        }
        assertTrue(auditoria.findAll().stream().anyMatch(a -> a.getAcao().equals("RESOLUCAO_REGISTRADA") && a.getAutorId().equals(f.tecnico().getId())));
        http.perform(multipart(rota(f)+"/resolver").file(dados("Outra tentativa duplicada")).file(png("arquivos"))
                .header("Authorization", bearer(f.tecnico()))).andExpect(status().isConflict());
        assertEquals(1, resolucoes.count());
    }

    @Test void reaberturaPreservaHistoricoMasExigeNovaComprovacaoNaProximaResolucao() throws Exception {
        var f = cenario();
        http.perform(multipart(rota(f)+"/resolver").file(dados("Primeira solução aplicada")).file(png("arquivos"))
                .header("Authorization", bearer(f.tecnico()))).andExpect(status().isOk());
        http.perform(post(rota(f)+"/reabrir").header("Authorization", bearer(f.cliente()))).andExpect(status().isOk());
        http.perform(multipart(rota(f)+"/resolver").file(dados("Tentando reutilizar evidência anterior"))
                .header("Authorization", bearer(f.tecnico()))).andExpect(status().isBadRequest());
        http.perform(multipart(rota(f)+"/resolver").file(dados("Segunda solução e nova verificação")).file(png("arquivos"))
                .header("Authorization", bearer(f.tecnico()))).andExpect(status().isOk());
        http.perform(get(rota(f)+"/resolucoes").header("Authorization", bearer(f.admin())))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(2))
                .andExpect(jsonPath("content[0].descricao").value("Segunda solução e nova verificação"));
    }

    @Test void somenteSuporteParticipanteDaEmpresaPodeResolver() throws Exception {
        var f = cenario(); var outra = empresa();
        var semParticipacao = usuario(PerfilUsuario.SUPORTE, f.empresa());
        var externo = usuario(PerfilUsuario.SUPORTE, outra);
        var global = usuario(PerfilUsuario.SUPER_ADMIN, null);
        for (var u : List.of(f.admin(), f.cliente(), semParticipacao, externo, global)) {
            http.perform(multipart(rota(f)+"/resolver").file(dados("Solução não autorizada")).file(png("arquivos"))
                    .header("Authorization", bearer(u))).andExpect(status().isForbidden());
        }
        http.perform(multipart(rota(f)+"/resolver").file(dados("Solução não autenticada")).file(png("arquivos")))
                .andExpect(status().isUnauthorized());
        assertEquals(0, resolucoes.count());
    }

    @Test void adminLeNotasInternasMasClienteNaoEOutraEmpresaNaoLeNada() throws Exception {
        var f = cenario();
        String chaveArquivo = "anexos/"+f.chamado().getId()+"/"+UUID.randomUUID();
        var anexo = anexos.saveAndFlush(Anexo.builder().chamado(f.chamado()).usuario(f.tecnico()).nomeArquivo("nota.png")
                .tipoConteudo("image/png").caminhoArquivo("db:"+chaveArquivo).tamanhoBytes(100).build());
        mensagens.saveAndFlush(Mensagem.builder().chamado(f.chamado()).usuario(f.tecnico()).anexo(anexo)
                .conteudo("NOTA_RESTRITA_DA_EQUIPE").visivelApenasSuporte(true).build());
        var arquivo = new ArquivoCompartilhado(); arquivo.setChave(chaveArquivo); arquivo.setConteudo(png("arquivos").getBytes()); arquivos.saveAndFlush(arquivo);
        http.perform(get(rota(f)).header("Authorization", bearer(f.admin()))).andExpect(status().isOk());
        http.perform(get(rota(f)+"/mensagens").header("Authorization", bearer(f.admin())))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].visivelApenasSuporte").value(true));
        http.perform(get(rota(f)+"/mensagens").header("Authorization", bearer(f.cliente())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        http.perform(get(rota(f)+"/anexos").header("Authorization", bearer(f.admin())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        http.perform(get("/api/chamados/anexos/"+anexo.getId()+"/download").header("Authorization", bearer(f.admin())))
                .andExpect(status().isOk());
        http.perform(get("/api/chamados/anexos/"+anexo.getId()+"/download").header("Authorization", bearer(f.cliente())))
                .andExpect(status().isNotFound());
        var externo = usuario(PerfilUsuario.ADMIN, empresa());
        var global = usuario(PerfilUsuario.SUPER_ADMIN, null);
        for (var u : List.of(externo, global)) {
            for (String caminho : List.of(rota(f), rota(f)+"/mensagens", rota(f)+"/anexos", rota(f)+"/resolucoes", "/api/chamados/anexos/"+anexo.getId()+"/download")) {
                http.perform(get(caminho).header("Authorization", bearer(u))).andExpect(status().isForbidden());
            }
        }
    }

    @Test void adminMesmoTecnicoLegadoNaoEscreveEmNenhumaRotaOperacional() throws Exception {
        var f = cenario(); f.chamado().adicionarTecnico(f.admin()); chamados.saveAndFlush(f.chamado());
        String jwt = bearer(f.admin());
        for (String corpo : List.of("{\"novoStatus\":\"RESOLVIDO\"}", "{\"novoStatus\":\"AGUARDANDO_CLIENTE\"}")) {
            http.perform(patch(rota(f)+"/status").header("Authorization", jwt).contentType("application/json").content(corpo)).andExpect(status().isForbidden());
        }
        for (String caminho : List.of("/reabrir", "/reclassificar-ia", "/assumir"))
            http.perform(post(rota(f)+caminho).header("Authorization", jwt)).andExpect(status().isForbidden());
        http.perform(post(rota(f)+"/mensagens").header("Authorization", jwt).contentType("application/json").content("{\"conteudo\":\"Tentativa de nota\",\"visivelApenasSuporte\":true}"))
                .andExpect(status().isForbidden());
        http.perform(multipart(rota(f)+"/anexos").file(png("arquivo")).header("Authorization", jwt)).andExpect(status().isForbidden());
        assertEquals(StatusChamado.EM_ATENDIMENTO, f.chamado().getStatus());
    }

    @Test @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void segundoArquivoMaliciosoRevertePrimeiroUploadEStatusSemEvidenciaParcial() throws Exception {
        var tx = new TransactionTemplate(transacoes);
        var f = tx.execute(s -> cenario());
        var executavel = new MockMultipartFile("arquivos", "disfarcado.png", "image/png", new byte[]{77,90,0,1,2,3});
        long antes = arquivos.count();
        http.perform(multipart(rota(f)+"/resolver").file(dados("Tentativa com um arquivo inválido")).file(png("arquivos")).file(executavel)
                .header("Authorization", bearer(f.tecnico()))).andExpect(status().isUnsupportedMediaType());
        tx.executeWithoutResult(s -> {
            assertEquals(StatusChamado.EM_ATENDIMENTO, chamados.findById(f.chamado().getId()).orElseThrow().getStatus());
            assertEquals(0, resolucoes.count()); assertEquals(antes, arquivos.count());
            assertTrue(anexos.findByChamadoIdOrderByEnviadoEmAscIdAsc(f.chamado().getId()).isEmpty());
        });
    }

    @Test void uploadExcedenteOuChamadoForaDeAtendimentoNaoResolve() throws Exception {
        var f = cenario();
        var grande = new MockMultipartFile("arquivos", "grande.png", "image/png", new byte[10*1024*1024+1]);
        http.perform(multipart(rota(f)+"/resolver").file(dados("Solução com arquivo muito grande")).file(grande)
                .header("Authorization", bearer(f.tecnico()))).andExpect(status().isPayloadTooLarge());
        f.chamado().setStatus(StatusChamado.EM_ANALISE); chamados.saveAndFlush(f.chamado());
        http.perform(multipart(rota(f)+"/resolver").file(dados("Solução fora do fluxo permitido")).file(png("arquivos"))
                .header("Authorization", bearer(f.tecnico()))).andExpect(status().isConflict());
    }

    @Test void exclusaoLimpaEvidenciasMasPreservaAuditoria() throws Exception {
        var f = cenario();
        http.perform(multipart(rota(f)+"/resolver").file(dados("Solução documentada para exclusão")).file(png("arquivos"))
                .header("Authorization", bearer(f.tecnico()))).andExpect(status().isOk());
        http.perform(delete(rota(f)).header("Authorization", bearer(f.admin()))).andExpect(status().isOk());
        em.flush();
        assertEquals(0, resolucoes.count());
        assertTrue(auditoria.findAll().stream().anyMatch(a -> a.getAcao().equals("CHAMADO_EXCLUIDO")));
    }

    private record Cenario(Empresa empresa, Usuario admin, Usuario tecnico, Usuario cliente, Chamado chamado) {}
    private Cenario cenario() {
        var e = empresa(); var admin = usuario(PerfilUsuario.ADMIN, e); var tecnico = usuario(PerfilUsuario.SUPORTE, e); var cliente = usuario(PerfilUsuario.CLIENTE, e);
        var c = Chamado.builder().empresa(e).solicitante(cliente).responsavel(tecnico).status(StatusChamado.EM_ATENDIMENTO)
                .categoria(CategoriaChamado.ERRO_FUNCIONAL).prioridade(Prioridade.MEDIA)
                .protocolo("COB-"+UUID.randomUUID().toString().substring(0,12)).titulo("Chamado para solução").descricao("Problema de acesso ao sistema").build();
        c.adicionarTecnico(tecnico); chamados.saveAndFlush(c);
        return new Cenario(e, admin, tecnico, cliente, c);
    }
    private Empresa empresa() { return empresas.saveAndFlush(Empresa.builder().nome("Empresa teste").cnpj(UUID.randomUUID().toString().substring(0,18)).build()); }
    private Usuario usuario(PerfilUsuario perfil, Empresa e) { return usuarios.saveAndFlush(Usuario.builder().nome("Pessoa teste").email(UUID.randomUUID()+"@teste.invalid").senhaHash("sintetica").perfil(perfil).empresa(e).aprovado(true).build()); }
    private String bearer(Usuario u) { return "Bearer "+tokens.gerar(u).valor(); }
    private String rota(Cenario f) { return "/api/chamados/"+f.chamado().getIdPublico(); }
    private MockMultipartFile dados(String descricao) { return new MockMultipartFile("resolucao", "", "application/json", json.writeValueAsBytes(Map.of("descricao", descricao))); }
    private MockMultipartFile png(String parte) throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_RGB), "png", bytes);
        return new MockMultipartFile(parte, "comprovacao.png", "image/png", bytes.toByteArray());
    }
}
