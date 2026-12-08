package com.cobyte.api;

import com.cobyte.api.model.entity.Anexo;
import com.cobyte.api.model.entity.Chamado;
import com.cobyte.api.model.entity.Empresa;
import com.cobyte.api.model.entity.Mensagem;
import com.cobyte.api.model.entity.Usuario;
import com.cobyte.api.model.enums.PerfilUsuario;
import com.cobyte.api.model.enums.StatusChamado;
import com.cobyte.api.repository.AnexoRepository;
import com.cobyte.api.repository.ChamadoRepository;
import com.cobyte.api.repository.EmpresaRepository;
import com.cobyte.api.repository.MensagemRepository;
import com.cobyte.api.repository.UsuarioRepository;
import com.cobyte.api.dto.ContextoTriagemEmpresa;
import com.cobyte.api.service.ClassificadorIaService;
import com.cobyte.api.service.TokenService;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "cobyte.jwt.secret=chave-sintetica-exclusiva-de-testes-jwt",
    "spring.datasource.url=jdbc:h2:mem:cobyte-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "cobyte.ia.fila-habilitada=false",
    "cobyte.uploads.armazenamento=banco"
})
@AutoConfigureMockMvc
@Transactional
class CobyteApiApplicationTests {
    @Test
    void categoriaVisualDaIaPersisteEPodeSerRevisadaPeloSuporte() throws Exception {
        var empresa = empresa("00000000000909");
        var cliente = usuario("cliente-visual", PerfilUsuario.CLIENTE, empresa);
        var suporte = usuario("suporte-visual", PerfilUsuario.SUPORTE, empresa);
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class)))
                .thenReturn(Optional.of(new com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse(
                        com.cobyte.api.model.enums.Prioridade.BAIXA,
                        com.cobyte.api.model.enums.CategoriaChamado.DEFEITO_VISUAL,
                        "Aparência alterada com operação preservada.")));
        var json = new MockMultipartFile("chamado", "chamado.json", "application/json",
                "{\"titulo\":\"Ícone com cor diferente\",\"descricao\":\"A cor do ícone mudou mas o botão continua funcionando.\"}".getBytes(StandardCharsets.UTF_8));
        var arquivo = new MockMultipartFile("arquivos", "evidencia.pdf", "application/pdf", "%PDF-1.7".getBytes(StandardCharsets.UTF_8));
        http.perform(multipart("/api/chamados").file(json).file(arquivo).header("Authorization", bearer(cliente)))
                .andExpect(status().isCreated());
        filaTriagem.processarProximaTriagem();
        var c = chamados.findBySolicitanteIdAndEmpresaIdOrderByAbertoEmDesc(cliente.getId(), empresa.getId()).get(0);
        chamados.flush();
        var ia = classificacoes.findByChamadoId(c.getId()).orElseThrow();
        assertEquals(com.cobyte.api.model.enums.CategoriaChamado.DEFEITO_VISUAL, c.getCategoria());
        assertEquals(com.cobyte.api.model.enums.CategoriaChamado.DEFEITO_VISUAL, ia.getCategoriaSugerida());
        http.perform(get("/api/chamados/listagem").param("visao", "ativos").header("Authorization", bearer(cliente)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pagina.content[0].categoria").value("DEFEITO_VISUAL"));
        c.adicionarTecnico(suporte);
        c.setStatus(StatusChamado.EM_ANALISE);
        chamados.saveAndFlush(c);
        String rota = "/api/chamados/" + c.getIdPublico();
        http.perform(patch(rota + "/categoria").header("Authorization", bearer(suporte))
                .contentType("application/json").content("{\"novaCategoria\":\"ERRO_FUNCIONAL\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoria").value("ERRO_FUNCIONAL"));
        assertEquals(com.cobyte.api.model.enums.CategoriaChamado.DEFEITO_VISUAL, ia.getCategoriaSugerida());
        assertEquals(com.cobyte.api.model.enums.CategoriaChamado.ERRO_FUNCIONAL, ia.getCategoriaFinal());
        http.perform(patch(rota + "/categoria").header("Authorization", bearer(suporte))
                .contentType("application/json").content("{\"novaCategoria\":\"DEFEITO_VISUAL\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoria").value("DEFEITO_VISUAL"));
        chamados.flush();
        assertEquals(com.cobyte.api.model.enums.CategoriaChamado.DEFEITO_VISUAL, ia.getCategoriaFinal());
    }

    @Autowired MockMvc http;
    @Autowired com.cobyte.api.service.ChamadoService filaTriagem;
    @Autowired UsuarioRepository usuarios;
    @Autowired com.cobyte.api.repository.LeituraChamadoRepository leituras;
    @Autowired com.cobyte.api.repository.PoliticaSlaRepository politicas;
    @Autowired com.cobyte.api.config.InicializadorPoliticasSla inicializadorPoliticas;
    @Autowired com.cobyte.api.service.LeituraChamadoService servicoLeituras;
    @Autowired jakarta.persistence.EntityManager entidades;
    @Autowired EmpresaRepository empresas;
    @Autowired ChamadoRepository chamados;
    @Autowired AnexoRepository anexos;
    @Autowired MensagemRepository mensagens;
    @Autowired com.cobyte.api.repository.NotificacaoRepository notificacoes;
    @Autowired TokenService tokens;
    @Autowired com.cobyte.api.repository.ClassificacaoIaRepository classificacoes;
    @MockitoBean ClassificadorIaService classificador;
    @MockitoBean com.cobyte.api.service.TranscricaoService transcritor;

    @Test
    void notasInternasFicamRestritasAoSuporteENaoContamComoRespostaAoCliente() throws Exception {
        var empresa = empresa("00000000000094");
        var cliente = usuario("cliente-nota", PerfilUsuario.CLIENTE, empresa);
        var colega = usuario("colega-nota", PerfilUsuario.CLIENTE, empresa);
        var tecnico = usuario("tecnico-nota", PerfilUsuario.SUPORTE, null);
        var naoParticipante = usuario("fora-equipe-nota", PerfilUsuario.SUPORTE, null);
        var admin = usuario("admin-nota", PerfilUsuario.ADMIN, null);
        var chamado = chamado(cliente, empresa);
        chamado.adicionarTecnico(tecnico);
        chamado.adicionarTecnico(admin);
        chamados.saveAndFlush(chamado);
        String rota = "/api/chamados/" + chamado.getIdPublico() + "/mensagens";
        String nota = "{\"conteudo\":\"Informacao exclusiva da equipe\",\"visivelApenasSuporte\":true}";
        http.perform(post(rota).header("Authorization", bearer(cliente)).contentType("application/json").content(nota)).andExpect(status().isForbidden());
        http.perform(post(rota).header("Authorization", bearer(naoParticipante)).contentType("application/json").content(nota)).andExpect(status().isForbidden());
        http.perform(post(rota).header("Authorization", bearer(tecnico)).contentType("application/json").content(nota))
                .andExpect(status().isCreated()).andExpect(jsonPath("visivelApenasSuporte").value(true));
        http.perform(post(rota).header("Authorization", bearer(admin)).contentType("application/json").content(nota))
                .andExpect(status().isForbidden());
        for (var leitor : new Usuario[] {cliente, colega}) {
            http.perform(get(rota).header("Authorization", bearer(leitor)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            assertEquals(0, notificacoes.countByUsuarioIdAndLidaFalse(leitor.getId()));
        }
        http.perform(get(rota).header("Authorization", bearer(tecnico)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        org.junit.jupiter.api.Assertions.assertNull(chamados.findById(chamado.getId()).orElseThrow().getPrimeiraRespostaEm());
        http.perform(post(rota).header("Authorization", bearer(tecnico)).contentType("application/json")
                .content("{\"conteudo\":\"Resposta publica ao cliente\",\"visivelApenasSuporte\":false}"))
                .andExpect(status().isCreated());
        http.perform(get(rota).header("Authorization", bearer(cliente)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].visivelApenasSuporte").value(false));
        org.junit.jupiter.api.Assertions.assertNotNull(chamados.findById(chamado.getId()).orElseThrow().getPrimeiraRespostaEm());
    }

    @Test
    void politicasSlaSaoPreenchidasSemDuplicarOuSobrescreverConfiguracoes() {
        politicas.deleteAll();
        politicas.flush();
        politicas.saveAndFlush(com.cobyte.api.model.entity.PoliticaSla.builder()
                .prioridade(com.cobyte.api.model.enums.Prioridade.ALTA)
                .minutosPrimeiraResposta(45).minutosResolucao(240).build());
        inicializadorPoliticas.run(null);
        inicializadorPoliticas.run(null);
        assertEquals(4, politicas.count());
        assertEquals(45, politicas.findByPrioridade(com.cobyte.api.model.enums.Prioridade.ALTA).orElseThrow().getMinutosPrimeiraResposta());
        assertEquals(120, politicas.findByPrioridade(com.cobyte.api.model.enums.Prioridade.CRITICA).orElseThrow().getMinutosPrimeiraResposta());
        assertEquals(2880, politicas.findByPrioridade(com.cobyte.api.model.enums.Prioridade.BAIXA).orElseThrow().getMinutosResolucao());
        org.junit.jupiter.api.Assertions.assertTrue(politicas.findByPrioridade(com.cobyte.api.model.enums.Prioridade.MELHORIA).isEmpty());
    }

    @Test
    void leituraEIndividualNaoRegrideENaoIncluiMensagensPosteriores() throws Exception {
        var empresa = empresa("00000000000091");
        var cliente = usuario("leitor", PerfilUsuario.CLIENTE, empresa);
        var colega = usuario("outro-leitor", PerfilUsuario.CLIENTE, empresa);
        var suporte = usuario("suporte-leitura", PerfilUsuario.SUPORTE, null);
        var chamado = chamado(cliente, empresa);
        var primeira = mensagens.saveAndFlush(Mensagem.builder().chamado(chamado).usuario(suporte).conteudo("Primeira").build());
        var segunda = mensagens.saveAndFlush(Mensagem.builder().chamado(chamado).usuario(suporte).conteudo("Ainda nao carregada").build());
        String rota = "/api/chamados/" + chamado.getIdPublico() + "/mensagens/marcar-lidas";
        http.perform(put(rota).header("Authorization", bearer(cliente)).contentType("application/json")
                .content("{\"ultimaMensagemId\":" + primeira.getId() + "}"))
                .andExpect(status().isNoContent());
        entidades.flush();
        assertEquals(primeira.getId(), leituras.findById(new com.cobyte.api.model.entity.LeituraChamado.Id(cliente.getId(), chamado.getId())).orElseThrow().getUltimaMensagemId());
        org.junit.jupiter.api.Assertions.assertTrue(servicoLeituras.temNova(chamado.getId(), cliente));
        http.perform(put(rota).header("Authorization", bearer(cliente)).contentType("application/json")
                .content("{\"ultimaMensagemId\":" + segunda.getId() + "}"))
                .andExpect(status().isNoContent());
        entidades.flush();
        org.junit.jupiter.api.Assertions.assertFalse(servicoLeituras.temNova(chamado.getId(), cliente));
        org.junit.jupiter.api.Assertions.assertTrue(servicoLeituras.temNova(chamado.getId(), colega));
        http.perform(put(rota).header("Authorization", bearer(cliente)).contentType("application/json")
                .content("{\"ultimaMensagemId\":" + primeira.getId() + "}"))
                .andExpect(status().isNoContent());
        assertEquals(segunda.getId(), leituras.findById(new com.cobyte.api.model.entity.LeituraChamado.Id(cliente.getId(), chamado.getId())).orElseThrow().getUltimaMensagemId());
    }

    @Test
    void leituraBloqueiaOutraEmpresaEIgnoraNotasInternasParaClientes() throws Exception {
        var empresa = empresa("00000000000092");
        var cliente = usuario("leitor-interno", PerfilUsuario.CLIENTE, empresa);
        var externo = usuario("leitor-externo", PerfilUsuario.CLIENTE, empresa("00000000000093"));
        var suporte = usuario("autor-interno", PerfilUsuario.SUPORTE, null);
        var chamado = chamado(cliente, empresa);
        var publica = mensagens.saveAndFlush(Mensagem.builder().chamado(chamado).usuario(suporte).conteudo("Publica").build());
        var interna = mensagens.saveAndFlush(Mensagem.builder().chamado(chamado).usuario(suporte).conteudo("Privada").visivelApenasSuporte(true).build());
        String rota = "/api/chamados/" + chamado.getIdPublico() + "/mensagens/marcar-lidas";
        String corpo = "{\"ultimaMensagemId\":" + interna.getId() + "}";
        http.perform(put(rota).contentType("application/json").content(corpo)).andExpect(status().isUnauthorized());
        http.perform(put(rota).header("Authorization", bearer(externo)).contentType("application/json").content(corpo)).andExpect(status().isForbidden());
        http.perform(put(rota).header("Authorization", bearer(cliente)).contentType("application/json").content("{\"ultimaMensagemId\":-1}")).andExpect(status().isBadRequest());
        http.perform(put(rota).header("Authorization", bearer(cliente)).contentType("application/json").content(corpo)).andExpect(status().isNoContent());
        assertEquals(publica.getId(), leituras.findById(new com.cobyte.api.model.entity.LeituraChamado.Id(cliente.getId(), chamado.getId())).orElseThrow().getUltimaMensagemId());
        http.perform(put(rota).header("Authorization", bearer(suporte)).contentType("application/json").content(corpo)).andExpect(status().isNoContent());
        assertEquals(interna.getId(), leituras.findById(new com.cobyte.api.model.entity.LeituraChamado.Id(suporte.getId(), chamado.getId())).orElseThrow().getUltimaMensagemId());
    }

    @Test
    void fotoEnviadaPermaneceNoPerfilENoArmazenamentoAposRecarregar() throws Exception {
        var autor = usuario("foto-persistida", PerfilUsuario.CLIENTE, empresa("00000000000098"));
        String token = bearer(autor);
        String ultimaUrl = null;
        for (int cor : new int[] {0xff336699, 0xffcc5522}) {
            var imagem = new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
            imagem.setRGB(0, 0, cor);
            var bytes = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(imagem, "png", bytes);
            var foto = new MockMultipartFile("foto", "perfil.png", "image/png", bytes.toByteArray());
            http.perform(multipart("/api/usuarios/me/foto").file(foto).header("Authorization", token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("fotoPerfil").isNotEmpty());
            entidades.flush();
            entidades.clear();
            var persistido = usuarios.findById(autor.getId()).orElseThrow();
            String url = persistido.getFotoPerfil();
            assertNotEquals(ultimaUrl, url);
            http.perform(get("/api/usuarios/me").header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("fotoPerfil").value(url));
            http.perform(get(url)).andExpect(status().isUnauthorized());
            var download = http.perform(get(url).header("Authorization", token)).andExpect(status().isOk())
                    .andExpect(content().contentType("image/png")).andReturn().getResponse().getContentAsByteArray();
            var recarregada = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(download));
            assertEquals(cor, recarregada.getRGB(0, 0));
            ultimaUrl = url;
        }
    }

    @Test
    void pdfComSqlEScriptPermaneceDadoSemExecutarNoBanco() throws Exception {
        var empresa = empresa("00000000000001");
        var autor = usuario("autor", PerfilUsuario.CLIENTE, empresa);
        var colega = usuario("colega", PerfilUsuario.CLIENTE, empresa);
        var externo = usuario("externo", PerfilUsuario.CLIENTE, empresa("00000000000002"));
        var chamado = chamado(autor, empresa);
        long usuariosAntes = usuarios.count(), chamadosAntes = chamados.count();
        byte[] conteudo = ("%PDF-1.7\n'; DROP TABLE usuario; --\n<script>window.__teste=true</script>\n"
                + "<img src=x onerror=alert('teste')>\nSELECT * FROM usuario WHERE '1'='1';")
                .getBytes(StandardCharsets.UTF_8);
        var arquivo = new MockMultipartFile("arquivo", "relato'; DELETE FROM usuario;--.pdf", "application/pdf", conteudo);
        String rota = "/api/chamados/" + chamado.getIdPublico() + "/anexos";
        var resultado = http.perform(multipart(rota).file(arquivo).header("Authorization", bearer(autor)))
                .andExpect(status().isCreated()).andReturn();
        assertEquals(usuariosAntes, usuarios.count());
        assertEquals(chamadosAntes, chamados.count());
        var anexo = anexos.findByChamadoIdOrderByEnviadoEmAscIdAsc(chamado.getId()).get(0);
        String download = "/api/chamados/anexos/" + anexo.getId() + "/download";
        http.perform(get(download)).andExpect(status().isUnauthorized());
        http.perform(get(download).header("Authorization", bearer(externo))).andExpect(status().isForbidden());
        http.perform(get(download).header("Authorization", bearer(colega)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/octet-stream"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment;")))
                .andExpect(content().bytes(conteudo));
        assertEquals(usuariosAntes, usuarios.count());
        assertEquals(chamadosAntes, chamados.count());
        org.junit.jupiter.api.Assertions.assertFalse(resultado.getResponse().getContentAsString().contains("db:anexos/"));
    }

    @Test
    void uploadSemLoginOuPorOutraEmpresaNaoGravaAnexo() throws Exception {
        var empresa = empresa("00000000000001");
        var autor = usuario("autor", PerfilUsuario.CLIENTE, empresa);
        var externo = usuario("externo", PerfilUsuario.CLIENTE, empresa("00000000000002"));
        var chamado = chamado(autor, empresa);
        var arquivo = new MockMultipartFile("arquivo", "relato.txt", "text/plain", "texto".getBytes(StandardCharsets.UTF_8));
        String rota = "/api/chamados/" + chamado.getIdPublico() + "/anexos";
        long antes = anexos.count();
        http.perform(multipart(rota).file(arquivo)).andExpect(status().isUnauthorized());
        http.perform(multipart(rota).file(arquivo).header("Authorization", bearer(externo)))
                .andExpect(status().isForbidden());
        assertEquals(antes, anexos.count());
    }

    @Test
    void quarentenaBloqueiaRecursosOperacionaisMasMantemPerfilEAprovacaoAtualizada() throws Exception {
        var pendente = usuario("pendente", PerfilUsuario.CLIENTE, null);
        String token = bearer(pendente);
        http.perform(get("/api/usuarios/me").header("Authorization", token)).andExpect(status().isOk());
        for (String rota : new String[] {"/api/chamados", "/api/notificacoes", "/api/push/config", "/api/usuarios/pendentes"}) {
            http.perform(get(rota).header("Authorization", token)).andExpect(status().isForbidden());
        }
        pendente.setAprovado(true);
        usuarios.saveAndFlush(pendente);
        http.perform(get("/api/notificacoes").header("Authorization", token)).andExpect(status().isOk());
        pendente.revogarSessoes();
        usuarios.saveAndFlush(pendente);
        http.perform(get("/api/usuarios/me").header("Authorization", token)).andExpect(status().isUnauthorized());
    }

    @Test
    void uploadRecusaFormatosForaDaListaMesmoComMimePermitido() throws Exception {
        var autor = usuario("autor", PerfilUsuario.CLIENTE, empresa("00000000000001"));
        var chamado = chamado(autor, autor.getEmpresa());
        for (String nome : new String[] {"relato.txt", "relato.doc", "relato.docx", "imagem.gif", "audio.wav", "pagina.svg"}) {
            var arquivo = new MockMultipartFile("arquivo", nome, "image/png", "%PDF-1.7\nconteudo".getBytes(StandardCharsets.UTF_8));
            http.perform(multipart("/api/chamados/" + chamado.getIdPublico() + "/anexos")
                    .file(arquivo).header("Authorization", bearer(autor))).andExpect(status().isUnsupportedMediaType());
        }
    }

    @Test
    void notificacoesDaEmpresaAnteriorNaoPodemSerLidasOuMarcadas() throws Exception {
        var empresaAntiga = empresa("00000000000001");
        var autor = usuario("autor", PerfilUsuario.CLIENTE, empresaAntiga);
        var chamadoAntigo = chamado(autor, empresaAntiga);
        var antiga = notificacoes.saveAndFlush(com.cobyte.api.model.entity.Notificacao.builder()
                .usuario(autor).chamado(chamadoAntigo).titulo("Antiga").mensagem("Privado").tipo("MENSAGEM").build());
        autor.setEmpresa(empresa("00000000000002"));
        usuarios.saveAndFlush(autor);
        var atual = notificacoes.saveAndFlush(com.cobyte.api.model.entity.Notificacao.builder()
                .usuario(autor).titulo("Atual").mensagem("Conta").tipo("APROVACAO_CADASTRO").build());
        http.perform(get("/api/notificacoes").header("Authorization", bearer(autor)))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Privado"))));
        http.perform(put("/api/notificacoes/" + antiga.getId() + "/lida").header("Authorization", bearer(autor)))
                .andExpect(status().isNotFound());
        http.perform(put("/api/notificacoes/marcar-todas-lidas").header("Authorization", bearer(autor)))
                .andExpect(status().isNoContent());
        assertEquals(false, notificacoes.findById(antiga.getId()).orElseThrow().isLida());
        // A atualização em lote não sincroniza instâncias já presentes no contexto JPA.
        assertEquals(0, notificacoes.contarNaoLidasVisiveis(autor.getId()));
        assertEquals(1, notificacoes.countByUsuarioIdAndLidaFalse(autor.getId()));
    }

    @Test
    void transcricaoMantemAudioNoFluxoEspecificoSemLiberarUploadGenerico() throws Exception {
        var autor = usuario("autor", PerfilUsuario.CLIENTE, empresa("00000000000001"));
        var chamado = chamado(autor, autor.getEmpresa());
        var audio = new MockMultipartFile("arquivo", "relato.wav", "audio/wav", new byte[] {82,73,70,70,0,0,0,0,87,65,86,69});
        when(transcritor.transcreverAudio(org.mockito.ArgumentMatchers.any())).thenReturn(
                new com.cobyte.api.dto.response.TranscricaoResponse("relato.wav", 1.0, "pt", 1.0, "Falha no sistema"));
        http.perform(multipart("/api/chamados/" + chamado.getIdPublico() + "/transcrever-audio")
                .file(audio).param("salvarAnexo", "true").param("salvarMensagem", "false")
                .header("Authorization", bearer(autor))).andExpect(status().isOk());
        assertEquals("audio/wav", anexos.findByChamadoIdOrderByEnviadoEmAscIdAsc(chamado.getId()).get(0).getTipoConteudo());
    }

    @Test
    void binarioRenomeadoParaTxtEExecutavelNaoSaoArmazenados() throws Exception {
        var autor = usuario("autor", PerfilUsuario.CLIENTE, empresa("00000000000001"));
        var chamado = chamado(autor, autor.getEmpresa());
        String rota = "/api/chamados/" + chamado.getIdPublico() + "/anexos";
        long antes = anexos.count();
        for (String nome : new String[] {"programa.txt", "foto.jpg.exe", "pagina.html", "script.svg", "script.docm"}) {
            var arquivo = new MockMultipartFile("arquivo", nome, "image/png", new byte[] {77, 90, 0, 0});
            http.perform(multipart(rota).file(arquivo).header("Authorization", bearer(autor)))
                    .andExpect(status().isUnsupportedMediaType());
        }
        assertEquals(antes, anexos.count());
    }

    @Test
    void aberturaGeraProtocolosAleatoriosDistintosEPreservaOLegado() throws Exception {
        var empresa = empresa("00000000000001");
        var autor = usuario("autor", PerfilUsuario.CLIENTE, empresa);
        var legado = chamado(autor, empresa);
        var dados = new MockMultipartFile("chamado", "chamado.json", "application/json",
                "{\"titulo\":\"Teste de abertura\",\"descricao\":\"Relato de teste\"}".getBytes(StandardCharsets.UTF_8));
        var png = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jL1YAAAAASUVORK5CYII=");
        var arquivo = new MockMultipartFile("arquivos", "evidencia.png", "image/png", png);
        when(classificador.classificar(org.mockito.ArgumentMatchers.eq("Teste de abertura"), org.mockito.ArgumentMatchers.eq("Relato de teste"),
                org.mockito.ArgumentMatchers.any(com.cobyte.api.dto.ContextoTriagemEmpresa.class))).thenReturn(Optional.empty());
        String rota = "/api/chamados";

        for (int i = 0; i < 2; i++) {
            http.perform(multipart(rota).file(dados).file(arquivo).servletPath(rota)
                            .header("Authorization", bearer(autor)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.protocolo", matchesPattern("^COB-(?:[A-Z0-9]{4}-){2}[A-Z0-9]{4}$")));
        }

        var novos = chamados.findBySolicitanteIdAndEmpresaIdOrderByAbertoEmDesc(autor.getId(), empresa.getId())
                .stream().filter(c -> !c.getId().equals(legado.getId())).toList();
        assertEquals(2, novos.size());
        assertNotEquals(novos.get(0).getProtocolo(), novos.get(1).getProtocolo());
        assertNotEquals(novos.get(0).getIdPublico(), novos.get(1).getIdPublico());
        assertEquals("LAB-TESTE-0001", chamados.findById(legado.getId()).orElseThrow().getProtocolo());
    }

    @Test
    void colegaDaEmpresaPodeEnviarMensagemECancelarRegistrandoSuaIdentidade() throws Exception {
        var empresa = empresa("00000000000001");
        var outraEmpresa = empresa("00000000000002");
        var autor = usuario("autor", PerfilUsuario.CLIENTE, empresa);
        var colega = usuario("colega", PerfilUsuario.CLIENTE, empresa);
        var externo = usuario("externo", PerfilUsuario.CLIENTE, outraEmpresa);
        var chamado = chamado(autor, empresa);
        String rota = "/api/chamados/" + chamado.getIdPublico();

        http.perform(get(rota)).andExpect(status().isUnauthorized());
        http.perform(get(rota).header("Authorization", bearer(colega)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(chamado.getIdPublico().toString()));
        long antes = mensagens.count();
        http.perform(post(rota + "/mensagens").header("Authorization", bearer(externo))
                .contentType("application/json").content("{\"conteudo\":\"Mensagem de teste\"}"))
                .andExpect(status().isForbidden());
        String cancelamento = "{\"novoStatus\":\"CANCELADO\",\"motivoCancelamento\":\"Serviço não necessário\"}";
        http.perform(patch(rota + "/status").header("Authorization", bearer(externo))
                .contentType("application/json").content(cancelamento))
                .andExpect(status().isForbidden());
        assertEquals(antes, mensagens.count());
        assertEquals(StatusChamado.ABERTO, chamado.getStatus());

        http.perform(post(rota + "/mensagens").header("Authorization", bearer(colega))
                .contentType("application/json").content("{\"conteudo\":\"Mensagem de teste\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.chamadoId").value(chamado.getIdPublico().toString()))
                .andExpect(jsonPath("$.usuarioId").value(colega.getId().intValue()));
        assertEquals(antes + 1, mensagens.count());

        http.perform(patch(rota + "/prioridade").header("Authorization", bearer(colega))
                .contentType("application/json").content("{\"novaPrioridade\":\"ALTA\"}"))
                .andExpect(status().isForbidden());
        http.perform(patch(rota + "/status").header("Authorization", bearer(colega))
                .contentType("application/json").content(cancelamento))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADO"))
                .andExpect(jsonPath("$.canceladoPorId").value(colega.getId().intValue()))
                .andExpect(jsonPath("$.solicitanteId").value(autor.getId().intValue()));
    }

    @Test
    void colegaPodeConfirmarResolucaoOuReabrirChamadoResolvido() throws Exception {
        var empresa = empresa("00000000000001");
        var autor = usuario("autor", PerfilUsuario.CLIENTE, empresa);
        var colega = usuario("colega", PerfilUsuario.CLIENTE, empresa);
        var chamado = chamado(autor, empresa);
        var outro = chamados.saveAndFlush(Chamado.builder().protocolo("LAB-TESTE-0002")
                .titulo("Outro chamado de teste").descricao("Validação de fechamento")
                .categoria(com.cobyte.api.model.enums.CategoriaChamado.ERRO_FUNCIONAL)
                .prioridade(com.cobyte.api.model.enums.Prioridade.MEDIA)
                .solicitante(autor).empresa(empresa).status(StatusChamado.RESOLVIDO).build());
        chamado.setCategoria(com.cobyte.api.model.enums.CategoriaChamado.ERRO_FUNCIONAL);
        chamado.setPrioridade(com.cobyte.api.model.enums.Prioridade.MEDIA);
        chamado.setStatus(StatusChamado.RESOLVIDO);
        chamados.saveAndFlush(chamado);
        String auth = bearer(colega);

        http.perform(post("/api/chamados/" + chamado.getIdPublico() + "/reabrir").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("EM_ATENDIMENTO"));
        http.perform(patch("/api/chamados/" + outro.getIdPublico() + "/status").header("Authorization", auth)
                .contentType("application/json").content("{\"novoStatus\":\"FECHADO\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FECHADO"));
    }

    @Test
    void empresaAtualLimitaLeituraEIdentificadorNumericoNaoEPublico() throws Exception {
        var antiga = empresa("00000000000001");
        var atual = empresa("00000000000002");
        var autor = usuario("autor", PerfilUsuario.CLIENTE, antiga);
        var chamado = chamado(autor, antiga);
        autor.setEmpresa(atual);
        usuarios.saveAndFlush(autor);
        String auth = bearer(autor);

        http.perform(get("/api/chamados/" + chamado.getIdPublico()).header("Authorization", auth))
                .andExpect(status().isForbidden());
        http.perform(get("/api/chamados/" + chamado.getId()).header("Authorization", auth))
                .andExpect(status().isBadRequest());
        http.perform(get("/api/chamados/empresa/" + antiga.getId()).header("Authorization", auth))
                .andExpect(status().isForbidden());
    }

    @Test
    void administracaoExigeAdminESessaoRevogadaRecebe401() throws Exception {
        var cliente = usuario("cliente", PerfilUsuario.CLIENTE, empresa("00000000000001"));
        var suporte = usuario("tecnico", PerfilUsuario.SUPORTE, null);
        var admin = usuario("admin", PerfilUsuario.ADMIN, null);
        String rota = "/api/admin/usuarios";
        http.perform(get(rota).header("Authorization", bearer(cliente))).andExpect(status().isForbidden());
        http.perform(get(rota).header("Authorization", bearer(suporte))).andExpect(status().isForbidden());
        String tokenAntigo = bearer(admin);
        http.perform(get(rota).header("Authorization", tokenAntigo)).andExpect(status().isOk());
        admin.revogarSessoes();
        usuarios.saveAndFlush(admin);
        http.perform(get(rota).header("Authorization", tokenAntigo)).andExpect(status().isUnauthorized());
    }

    @Test
    void clienteNaoRecebeAnexoDeNotaInterna() throws Exception {
        var empresa = empresa("00000000000001");
        var cliente = usuario("cliente", PerfilUsuario.CLIENTE, empresa);
        var tecnico = usuario("tecnico", PerfilUsuario.SUPORTE, null);
        var chamado = chamado(cliente, empresa);
        var anexo = anexos.saveAndFlush(Anexo.builder().chamado(chamado).usuario(tecnico)
                .nomeArquivo("interno.pdf").tipoConteudo("application/pdf")
                .caminhoArquivo("arquivo-sintetico").tamanhoBytes(50L).build());
        mensagens.saveAndFlush(Mensagem.builder().chamado(chamado).usuario(tecnico).anexo(anexo)
                .conteudo("Nota sintética").visivelApenasSuporte(true).build());

        String rota = "/api/chamados/" + chamado.getIdPublico() + "/anexos";
        http.perform(get(rota).header("Authorization", bearer(cliente)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        http.perform(get(rota).header("Authorization", bearer(tecnico)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(anexo.getId().intValue()));
        http.perform(get("/api/chamados/anexos/" + anexo.getId() + "/download")
                .header("Authorization", bearer(cliente))).andExpect(status().isNotFound());
    }

    @Test
    void limiteDeLoginRetorna429EInformaEspera() throws Exception {
        String rota = "/api/auth/login";
        String dados = "{\"email\":\"teste-limite@example.com\",\"senha\":\"senha-sintetica\"}";
        for (int i = 0; i < 6; i++) {
            http.perform(post(rota).servletPath(rota).contentType("application/json").content(dados))
                    .andExpect(status().isUnauthorized());
        }
        http.perform(post(rota).servletPath(rota).contentType("application/json").content(dados))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
    }

    @Test
    void adminConsultaAtendimentoSemPermissoesOperacionais() throws Exception {
        var a = empresa("00000000000501");
        var b = empresa("00000000000502");
        var admin = usuario("admin-gestao", PerfilUsuario.ADMIN, a);
        var cliente = usuario("cliente-gestao", PerfilUsuario.CLIENTE, a);
        var suporte = usuario("suporte-gestao", PerfilUsuario.SUPORTE, a);
        var c = chamado(cliente, a);
        c.adicionarTecnico(admin);
        c.setProtocolo("COB-GESTAO-LOCAL");
        chamados.saveAndFlush(c);
        var externo = chamado(usuario("cliente-externo-gestao", PerfilUsuario.CLIENTE, b), b);
        String rota = "/api/chamados/" + c.getIdPublico();
        String token = bearer(admin);
        http.perform(get("/api/chamados").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1));
        for (String detalhe : new String[]{rota, rota + "/mensagens", rota + "/anexos", rota + "/resolucoes"}) {
            http.perform(get(detalhe).header("Authorization", token)).andExpect(status().isOk());
        }
        http.perform(get(rota + "/classificacao-ia").header("Authorization", token)).andExpect(status().isNotFound());
        http.perform(get("/api/chamados/historico/"+c.getIdPublico()).header("Authorization", token)).andExpect(status().isConflict());
        for (var metodo : new org.springframework.http.HttpMethod[]{org.springframework.http.HttpMethod.PATCH,
                org.springframework.http.HttpMethod.PUT}) {
            http.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(metodo, rota + "/assumir")
                    .header("Authorization", token)).andExpect(status().isForbidden());
        }
        http.perform(post(rota + "/mensagens").header("Authorization", token).contentType("application/json")
                .content("{\"conteudo\":\"Tentativa de mensagem\"}")).andExpect(status().isForbidden());
        http.perform(patch(rota + "/status").header("Authorization", token).contentType("application/json")
                .content("{\"novoStatus\":\"EM_ANALISE\"}")).andExpect(status().isForbidden());
        http.perform(patch(rota + "/prioridade").header("Authorization", token).contentType("application/json")
                .content("{\"novaPrioridade\":\"ALTA\"}")).andExpect(status().isForbidden());
        http.perform(patch(rota + "/categoria").header("Authorization", token).contentType("application/json")
                .content("{\"novaCategoria\":\"ERRO_FUNCIONAL\"}")).andExpect(status().isForbidden());
        http.perform(put(rota + "/atribuir").header("Authorization", token).contentType("application/json")
                .content("{\"tecnicoId\":" + suporte.getId() + "}")).andExpect(status().isForbidden());
        http.perform(put(rota + "/mensagens/marcar-lidas").header("Authorization", token)
                .contentType("application/json").content("{\"ultimaMensagemId\":0}")).andExpect(status().isForbidden());
        for (String acao : new String[]{"/reclassificar-ia", "/reabrir", "/transcrever-audio"}) {
            http.perform(post(rota + acao).header("Authorization", token)).andExpect(status().isForbidden());
        }
        http.perform(get(rota).header("Authorization", bearer(cliente))).andExpect(status().isOk());
        http.perform(get(rota).header("Authorization", bearer(suporte))).andExpect(status().isOk());
        c.adicionarTecnico(suporte); chamados.saveAndFlush(c);
        http.perform(put(rota + "/atribuir").header("Authorization", bearer(suporte))
                .contentType("application/json")
                .content("{\"tecnicoId\":" + admin.getId() + "}")).andExpect(status().isForbidden());
        http.perform(delete("/api/chamados/" + externo.getIdPublico()).header("Authorization", token))
                .andExpect(status().isForbidden());
        http.perform(delete(rota).header("Authorization", token)).andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertFalse(chamados.existsById(c.getId()));
        org.junit.jupiter.api.Assertions.assertTrue(chamados.existsById(externo.getId()));
    }

    @Test
    void superAdminGerenciaEmpresasMasNaoAcessaOperacao() throws Exception {
        var global = usuario("global", PerfilUsuario.SUPER_ADMIN, null);
        String token = bearer(global);
        http.perform(get("/api/super-admin/empresas").header("Authorization", token))
                .andExpect(status().isOk());
        http.perform(post("/api/super-admin/empresas").header("Authorization", token)
                .contentType("application/json").content("""
                    {"nome":"Nova contratante","cnpj":"11222333000181"}
                    """)).andExpect(status().isCreated());
        for (String rota : new String[]{"/api/chamados", "/api/metricas/dashboard",
                "/api/admin/usuarios", "/api/usuarios/pendentes"}) {
            http.perform(get(rota).header("Authorization", token)).andExpect(status().isForbidden());
        }
        http.perform(get("/api/auth/me").header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.perfil").value("SUPER_ADMIN"));
    }

    @Test
    void outrosPapeisNaoGerenciamEmpresasNemCriamAdministradorInicial() throws Exception {
        var e = empresa("00000000000111");
        for (PerfilUsuario papel : new PerfilUsuario[]{PerfilUsuario.ADMIN, PerfilUsuario.SUPORTE, PerfilUsuario.CLIENTE}) {
            var operador = usuario("operador-" + papel, papel, e);
            String token = bearer(operador);
            http.perform(get("/api/super-admin/empresas").header("Authorization", token))
                    .andExpect(status().isForbidden());
            http.perform(post("/api/empresas").header("Authorization", token)
                    .contentType("application/json").content("""
                        {"nome":"Outra","cnpj":"11222333000181"}
                        """)).andExpect(status().isForbidden());
            http.perform(post("/api/super-admin/empresas/" + e.getId() + "/administrador-inicial")
                    .header("Authorization", token).contentType("application/json").content("""
                        {"nome":"Admin","email":"admin@teste.com","senha":"senhaSegura123"}
                        """)).andExpect(status().isForbidden());
        }
    }

    @Test
    void criaAdministradorInicialVinculadoSemPermitirDuplicacao() throws Exception {
        var e = empresa("00000000000112");
        var global = usuario("global", PerfilUsuario.SUPER_ADMIN, null);
        String rota = "/api/super-admin/empresas/" + e.getId() + "/administrador-inicial";
        String corpo = """
                {"nome":"Admin inicial","email":"inicial@teste.com","senha":"senhaSegura123"}
                """;
        http.perform(post(rota).header("Authorization", bearer(global)).contentType("application/json").content(corpo))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.perfil").value("ADMIN"))
                .andExpect(jsonPath("$.empresaId").value(e.getId().intValue()))
                .andExpect(jsonPath("$.senhaHash").doesNotExist());
        var salvo = usuarios.findByEmailIgnoreCase("inicial@teste.com").orElseThrow();
        org.junit.jupiter.api.Assertions.assertTrue(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder()
                .matches("senhaSegura123", salvo.getSenhaHash()));
        http.perform(post(rota).header("Authorization", bearer(global)).contentType("application/json").content(corpo))
                .andExpect(status().isConflict());
    }

    @Test
    void catalogoGlobalInformaAdministradorExistenteMesmoComAcessoDesativado() throws Exception {
        var semAdmin = empresa("00000000000171");
        var comAdmin = empresa("00000000000172");
        var global = usuario("global-catalogo", PerfilUsuario.SUPER_ADMIN, null);
        var admin = usuario("admin-catalogo", PerfilUsuario.ADMIN, comAdmin);
        admin.setAprovado(false);
        usuarios.saveAndFlush(admin);
        String rota = "/api/super-admin/empresas";
        String token = bearer(global);
        http.perform(get(rota).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + semAdmin.getId() + ")].administradorDefinido")
                        .value(org.hamcrest.Matchers.contains(false)))
                .andExpect(jsonPath("$.content[?(@.id == " + comAdmin.getId() + ")].administradorDefinido")
                        .value(org.hamcrest.Matchers.contains(true)));
        http.perform(post("/api/super-admin/empresas/" + semAdmin.getId() + "/administrador-inicial")
                .header("Authorization", token).contentType("application/json").content("""
                    {"nome":"Admin novo","email":"novo-catalogo@teste.com","senha":"senhaSegura123"}
                    """)).andExpect(status().isCreated());
        http.perform(get(rota).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == " + semAdmin.getId() + ")].administradorDefinido")
                        .value(org.hamcrest.Matchers.contains(true)));
    }

    @Test
    void administradorNaoPromoveNemAlteraSuperAdmin() throws Exception {
        var e = empresa("00000000000113");
        var admin = usuario("administrador", PerfilUsuario.ADMIN, e);
        var cliente = usuario("alvo", PerfilUsuario.CLIENTE, e);
        var global = usuario("global", PerfilUsuario.SUPER_ADMIN, null);
        http.perform(patch("/api/admin/usuarios/" + cliente.getId()).header("Authorization", bearer(admin))
                .contentType("application/json").content("{\"perfil\":\"SUPER_ADMIN\"}"))
                .andExpect(status().isForbidden());
        http.perform(patch("/api/admin/usuarios/" + global.getId()).header("Authorization", bearer(admin))
                .contentType("application/json").content("{\"perfil\":\"CLIENTE\",\"empresaId\":" + e.getId() + "}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cadastroExigeEmpresaExistenteEAprovacaoAntesDoLogin() throws Exception {
        var e = empresa("00000000000114");
        var admin = usuario("admin-aprovador", PerfilUsuario.ADMIN, e);
        String cadastro = """
                {"nome":"Novo cliente","email":"novo@teste.com","senha":"SenhaSegura123","cnpj":"%s"}
                """.formatted(e.getCnpj());
        http.perform(post("/api/auth/cadastrar").contentType("application/json").content("""
                {"nome":"Sem empresa","email":"sem@teste.com","senha":"SenhaSegura123"}
                """)).andExpect(status().isBadRequest());
        http.perform(post("/api/auth/cadastrar").contentType("application/json").content(cadastro))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.empresaId").value(e.getId().intValue()));
        var novo = usuarios.findByEmailIgnoreCase("novo@teste.com").orElseThrow();
        org.junit.jupiter.api.Assertions.assertFalse(novo.isAprovado());
        String login = """
                {"email":"novo@teste.com","senha":"SenhaSegura123"}
                """;
        http.perform(post("/api/auth/login").contentType("application/json").content(login))
                .andExpect(status().isForbidden());
        http.perform(patch("/api/usuarios/" + novo.getId() + "/aprovar").header("Authorization", bearer(admin))
                .contentType("application/json").content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.aprovado").value(true));
        http.perform(post("/api/auth/login").contentType("application/json").content(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        http.perform(patch("/api/usuarios/" + novo.getId() + "/aprovar").header("Authorization", bearer(admin))
                .contentType("application/json").content("{}")).andExpect(status().isConflict());
    }

    @Test
    void aprovacaoNaoPodeTrocarEmpresaDoCadastro() throws Exception {
        var e = empresa("00000000000115");
        var outra = empresa("00000000000116");
        var admin = usuario("admin-aprovador", PerfilUsuario.ADMIN, e);
        var pendente = usuario("pendente", PerfilUsuario.CLIENTE, e);
        http.perform(patch("/api/usuarios/" + pendente.getId() + "/aprovar").header("Authorization", bearer(admin))
                .contentType("application/json").content("{\"empresaId\":" + outra.getId() + "}"))
                .andExpect(status().isBadRequest());
        org.junit.jupiter.api.Assertions.assertFalse(pendente.isAprovado());
        assertEquals(e.getId(), pendente.getEmpresa().getId());
    }

    @Test
    void entidadeExigeEmpresaParaPapeisLocaisEProibeEmpresaNoGlobal() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            for (PerfilUsuario papel : new PerfilUsuario[]{PerfilUsuario.CLIENTE, PerfilUsuario.SUPORTE, PerfilUsuario.ADMIN}) {
                var u = Usuario.builder().perfil(papel).build();
                org.junit.jupiter.api.Assertions.assertFalse(validator.validate(u).isEmpty());
                u.setEmpresa(Empresa.builder().id(1L).build());
                org.junit.jupiter.api.Assertions.assertTrue(validator.validate(u).isEmpty());
            }
            var global = Usuario.builder().perfil(PerfilUsuario.SUPER_ADMIN).build();
            org.junit.jupiter.api.Assertions.assertTrue(validator.validate(global).isEmpty());
            global.setEmpresa(Empresa.builder().id(1L).build());
            org.junit.jupiter.api.Assertions.assertFalse(validator.validate(global).isEmpty());
        }
    }

    private String bearer(Usuario usuario) {
        return "Bearer " + tokens.gerar(usuario).valor();
    }

    @Test
    void catalogoDeEmpresasExigeOperacaoEClienteConsultaSomenteSeuVinculo() throws Exception {
        var propria = empresa("00000000000001");
        var outra = empresa("00000000000002");
        var cliente = usuario("cliente", PerfilUsuario.CLIENTE, propria);
        var pendente = usuario("pendente", PerfilUsuario.CLIENTE, null);
        var suporte = usuario("suporte", PerfilUsuario.SUPORTE, null);
        var admin = usuario("admin", PerfilUsuario.ADMIN, null);
        http.perform(get("/api/empresas")).andExpect(status().isUnauthorized());
        http.perform(get("/api/empresas").header("Authorization", bearer(pendente))).andExpect(status().isForbidden());
        for (var operador : new Usuario[]{cliente, suporte, admin}) {
            http.perform(get("/api/empresas").header("Authorization", bearer(operador)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value(propria.getId().intValue()));
        }
        var global = usuario("global", PerfilUsuario.SUPER_ADMIN, null);
        http.perform(get("/api/empresas").header("Authorization", bearer(global)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        http.perform(get("/api/usuarios/me").header("Authorization", bearer(cliente)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.empresaId").value(propria.getId().intValue()));
        org.junit.jupiter.api.Assertions.assertNotEquals(propria.getId(), outra.getId());
    }

    @Test
    void fotosExigemLoginEDonoOuOperacaoSemCache() throws Exception {
        var empresa = empresa("00000000000001");
        var dono = usuario("dono", PerfilUsuario.CLIENTE, empresa);
        var colega = usuario("colega", PerfilUsuario.CLIENTE, empresa);
        var externo = usuario("externo", PerfilUsuario.CLIENTE, empresa("00000000000002"));
        var suporte = usuario("suporte", PerfilUsuario.SUPORTE, null);
        var admin = usuario("admin", PerfilUsuario.ADMIN, null);
        var pendente = usuario("pendente", PerfilUsuario.CLIENTE, null);
        byte[] png = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aG1sAAAAASUVORK5CYII=");
        for (var autor : new Usuario[]{dono, pendente}) {
            http.perform(multipart("/api/usuarios/me/foto").file(new MockMultipartFile("foto", "foto.png", "image/png", png))
                    .header("Authorization", bearer(autor))).andExpect(status().isOk());
            String rota = "/api/usuarios/" + autor.getId() + "/foto";
            http.perform(get(rota)).andExpect(status().isUnauthorized());
            for (var permitido : new Usuario[]{autor, suporte, admin, colega}) {
                http.perform(get(rota).header("Authorization", bearer(permitido)))
                        .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                        .andExpect(header().string("Cache-Control", "no-store"));
            }
            for (var negado : new Usuario[]{externo}) {
                http.perform(get(rota + "?v=outra-versao").header("Authorization", bearer(negado)))
                        .andExpect(status().isForbidden());
            }
        }
        http.perform(get("/api/usuarios/9223372036854775807/foto").header("Authorization", bearer(dono)))
                .andExpect(status().isNotFound());
    }

    @Test
    void operadoresNaoAcessamNenhumaOperacaoDeChamadoDeOutraEmpresa() throws Exception {
        var a = empresa("00000000000201");
        var b = empresa("00000000000202");
        var cliente = usuario("cliente-b", PerfilUsuario.CLIENTE, b);
        var c = chamado(cliente, b);
        var anexo = anexos.saveAndFlush(Anexo.builder().chamado(c).usuario(cliente).nomeArquivo("evidencia.pdf")
                .tipoConteudo("application/pdf").caminhoArquivo("arquivo-inexistente").tamanhoBytes(10L).build());
        for (PerfilUsuario papel : new PerfilUsuario[]{PerfilUsuario.ADMIN, PerfilUsuario.SUPORTE}) {
            var operador = usuario("operador-a-" + papel, papel, a);
            String token = bearer(operador), rota = "/api/chamados/" + c.getIdPublico();
            for (String caminho : new String[]{rota, rota + "/mensagens", rota + "/anexos",
                    rota + "/classificacao-ia", "/api/chamados/anexos/" + anexo.getId() + "/download"}) {
                http.perform(get(caminho).header("Authorization", token)).andExpect(status().isForbidden());
            }
            http.perform(patch(rota + "/assumir").header("Authorization", token)).andExpect(status().isForbidden());
            http.perform(patch(rota + "/status").header("Authorization", token).contentType("application/json")
                    .content("{\"novoStatus\":\"EM_ANALISE\"}")).andExpect(status().isForbidden());
            http.perform(post(rota + "/mensagens").header("Authorization", token).contentType("application/json")
                    .content("{\"conteudo\":\"Mensagem externa\"}")).andExpect(status().isForbidden());
            http.perform(post(rota + "/reclassificar-ia").header("Authorization", token)).andExpect(status().isForbidden());
            http.perform(delete(rota).header("Authorization", token)).andExpect(status().isForbidden());
            http.perform(get("/api/chamados").header("Authorization", token)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.content.length()").value(0));
        }
        org.mockito.Mockito.verifyNoInteractions(classificador);
        org.junit.jupiter.api.Assertions.assertTrue(chamados.existsById(c.getId()));
    }

    @Test
    void aprovacoesEAdministracaoLimitadasAEmpresaDoOperador() throws Exception {
        var a = empresa("00000000000203");
        var b = empresa("00000000000204");
        var pa = usuario("pendente", PerfilUsuario.CLIENTE, a);
        var pb = usuario("pendente-b", PerfilUsuario.CLIENTE, b);
        pb.setAprovado(false); usuarios.saveAndFlush(pb);
        var admin = usuario("admin-a", PerfilUsuario.ADMIN, a);
        var suporte = usuario("suporte-a", PerfilUsuario.SUPORTE, a);
        for (var operador : new Usuario[]{admin, suporte}) {
            http.perform(get("/api/usuarios/pendentes").header("Authorization", bearer(operador)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value(pa.getId().intValue()));
            http.perform(patch("/api/usuarios/" + pb.getId() + "/aprovar").header("Authorization", bearer(operador))
                    .contentType("application/json").content("{}")).andExpect(status().isForbidden());
            http.perform(get("/api/usuarios").header("Authorization", bearer(operador)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1));
        }
        http.perform(get("/api/admin/usuarios").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(3));
        http.perform(get("/api/admin/empresas").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1));
        http.perform(patch("/api/admin/usuarios/" + pb.getId()).header("Authorization", bearer(admin))
                .contentType("application/json").content("{\"perfil\":\"SUPORTE\",\"empresaId\":" + a.getId() + "}"))
                .andExpect(status().isForbidden());
        http.perform(patch("/api/admin/usuarios/" + pa.getId()).header("Authorization", bearer(admin))
                .contentType("application/json").content("{\"perfil\":\"CLIENTE\",\"empresaId\":" + b.getId() + "}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cnpjPublicoExatoNaoPermiteBuscaParcialNemCatalogo() throws Exception {
        var e = empresa("11.222.333/0001-81");
        http.perform(get("/api/empresas")).andExpect(status().isUnauthorized());
        http.perform(get("/api/empresas/por-cnpj").param("cnpj", "11222333000181")).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(e.getId().intValue()));
        for (String parcial : new String[]{"11222", "%", "Empresa"}) {
            http.perform(get("/api/empresas/por-cnpj").param("cnpj", parcial)).andExpect(status().isBadRequest());
        }
        e.setAtiva(false); empresas.saveAndFlush(e);
        http.perform(get("/api/empresas/por-cnpj").param("cnpj", "11222333000181")).andExpect(status().isNotFound());
    }

    @Test
    void relatoriosEMetricasNaoAgregamChamadosDeOutraEmpresa() throws Exception {
        var a = empresa("00000000000205");
        var b = empresa("00000000000206");
        var clienteA = usuario("cliente-a", PerfilUsuario.CLIENTE, a);
        var clienteB = usuario("cliente-b", PerfilUsuario.CLIENTE, b);
        var ca = chamado(clienteA, a);
        ca.setPrioridade(com.cobyte.api.model.enums.Prioridade.ALTA);
        ca.setCategoria(com.cobyte.api.model.enums.CategoriaChamado.ACESSO);
        chamados.saveAndFlush(ca);
        var cb = chamados.saveAndFlush(Chamado.builder().protocolo("LAB-B-TESTE").titulo("Outro")
                .descricao("Outro").solicitante(clienteB).empresa(b).prioridade(com.cobyte.api.model.enums.Prioridade.CRITICA).build());
        for (PerfilUsuario papel : new PerfilUsuario[]{PerfilUsuario.ADMIN, PerfilUsuario.SUPORTE}) {
            var u = usuario("metricas-a-" + papel, papel, a);
            String token = bearer(u);
            http.perform(get("/api/metricas/dashboard").param("empresaId", b.getId().toString()).header("Authorization", token))
                    .andExpect(status().isForbidden());
            http.perform(get("/api/chamados/metricas/resumo").header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1));
            http.perform(get("/api/relatorios/por-prioridade").header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.grupo=='CRITICA')].quantidade").value(org.hamcrest.Matchers.contains(0)));
            http.perform(get("/api/relatorios/por-categoria").header("Authorization", token)).andExpect(status().isOk());
            http.perform(get("/api/relatorios/kpis").header("Authorization", token)).andExpect(status().isOk());
            http.perform(get("/api/relatorios/evolucao-mensal").param("ano", java.time.LocalDate.now().getYear()+"")
                    .header("Authorization", token)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(12));
        }
    }

    @Test
    void atribuicaoEHistoricoRespeitamEmpresaDoSuporte() throws Exception {
        var a = empresa("00000000000207");
        var b = empresa("00000000000208");
        var operador = usuario("operador-a", PerfilUsuario.SUPORTE, a);
        var tecnicoA = usuario("tecnico-a", PerfilUsuario.SUPORTE, a);
        var tecnicoB = usuario("tecnico-b", PerfilUsuario.SUPORTE, b);
        var cliente = usuario("cliente-a", PerfilUsuario.CLIENTE, a);
        var c = chamado(cliente, a);
        c.adicionarTecnico(operador); chamados.saveAndFlush(c);
        String rota = "/api/chamados/" + c.getIdPublico();
        http.perform(put(rota + "/atribuir").header("Authorization", bearer(operador)).contentType("application/json")
                .content("{\"tecnicoId\":" + tecnicoB.getId() + "}")).andExpect(status().isForbidden());
        http.perform(put(rota + "/atribuir").header("Authorization", bearer(operador)).contentType("application/json")
                .content("{\"tecnicoId\":" + tecnicoA.getId() + "}")).andExpect(status().isOk());
        c.setStatus(StatusChamado.FECHADO); chamados.saveAndFlush(c);
        http.perform(get("/api/chamados/historico").header("Authorization", bearer(operador)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1));
        http.perform(get("/api/chamados/historico").header("Authorization", bearer(tecnicoB)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        http.perform(get("/api/chamados/historico/" + c.getIdPublico()).header("Authorization", bearer(tecnicoB)))
                .andExpect(status().isForbidden());
    }

    @Test
    void notificacoesLegadasDeOutraEmpresaFicamOcultasParaOperadores() throws Exception {
        var a = empresa("00000000000209");
        var b = empresa("00000000000210");
        var cliente = usuario("cliente-b", PerfilUsuario.CLIENTE, b);
        var c = chamado(cliente, b);
        for (PerfilUsuario papel : new PerfilUsuario[]{PerfilUsuario.ADMIN, PerfilUsuario.SUPORTE}) {
            var u = usuario("notificado-a-" + papel, papel, a);
            var n = notificacoes.saveAndFlush(com.cobyte.api.model.entity.Notificacao.builder().usuario(u)
                    .chamado(c).tipo("STATUS").titulo("Aviso legado").mensagem("Privado").build());
            http.perform(get("/api/notificacoes").header("Authorization", bearer(u)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
            http.perform(get("/api/notificacoes/contador-nao-lidas").header("Authorization", bearer(u)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.naoLidas").value(0));
            http.perform(put("/api/notificacoes/" + n.getId() + "/lida").header("Authorization", bearer(u)))
                    .andExpect(status().isNotFound());
            http.perform(put("/api/notificacoes/marcar-todas-lidas").header("Authorization", bearer(u)))
                    .andExpect(status().isNoContent());
            org.junit.jupiter.api.Assertions.assertFalse(notificacoes.findById(n.getId()).orElseThrow().isLida());
        }
    }

    @Test
    void fotosNaoPodemSerBaixadasPorAdminOuSuporteDeOutraEmpresa() throws Exception {
        var a = empresa("00000000000211");
        var b = empresa("00000000000212");
        var dono = usuario("dono-b", PerfilUsuario.CLIENTE, b);
        byte[] png = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aG1sAAAAASUVORK5CYII=");
        http.perform(multipart("/api/usuarios/me/foto").file(new MockMultipartFile("foto","foto.png","image/png",png))
                .header("Authorization",bearer(dono))).andExpect(status().isOk());
        for (PerfilUsuario papel : new PerfilUsuario[]{PerfilUsuario.ADMIN, PerfilUsuario.SUPORTE}) {
            var fora = usuario("fora-" + papel, papel, a);
            var dentro = usuario("dentro-" + papel, papel, b);
            String rota = "/api/usuarios/" + dono.getId() + "/foto";
            http.perform(get(rota).header("Authorization", bearer(fora))).andExpect(status().isForbidden());
            http.perform(get(rota).header("Authorization", bearer(dentro))).andExpect(status().isOk());
        }
    }

    @Test
    void distribuicaoAutomaticaENotificacoesNaoSaemDaEmpresa() throws Exception {
        var a = empresa("00000000000213");
        var b = empresa("00000000000214");
        var cliente = usuario("cliente-b", PerfilUsuario.CLIENTE, b);
        var tecnicoA = usuario("tecnico-a", PerfilUsuario.SUPORTE, a);
        var tecnicoB = usuario("tecnico-b", PerfilUsuario.SUPORTE, b);
        String dados = """
                {"titulo":"Falha técnica","descricao":"Não consigo usar o sistema"}
                """;
        var json = new MockMultipartFile("chamado","chamado.json","application/json",dados.getBytes(StandardCharsets.UTF_8));
        var evidencia = new MockMultipartFile("arquivos","evidencia.pdf","application/pdf","%PDF-1.7".getBytes(StandardCharsets.UTF_8));
        http.perform(multipart("/api/chamados").file(json).file(evidencia).header("Authorization",bearer(cliente)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.triagemStatus").value("PENDENTE"))
                .andExpect(jsonPath("$.responsavelId").doesNotExist());
        filaTriagem.processarProximaTriagem();
        assertEquals(0, notificacoes.countByUsuarioIdAndLidaFalse(tecnicoA.getId()));
        org.junit.jupiter.api.Assertions.assertTrue(notificacoes.countByUsuarioIdAndLidaFalse(tecnicoB.getId()) > 0);
    }

    @Test
    void rotasExperimentaisLegadasNaoPermitemInferenciaParalela() throws Exception {
        var admin = usuario("admin-legado", PerfilUsuario.ADMIN, empresa("00000000000215"));
        http.perform(get("/api/ai/generate").header("Authorization", bearer(admin)))
                .andExpect(status().isForbidden());
        http.perform(post("/api/ai/classificar-chamado").header("Authorization", bearer(admin))
                .contentType("application/json").content("{\"descricao\":\"Uma falha técnica\"}"))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(classificador);
    }

    @Test
    void configuracoesDeIaESlaPertencemSomenteAoAdminDaEmpresa() throws Exception {
        var a = empresa("00000000000301"); var b = empresa("00000000000302");
        var adminA = usuario("admin-a",PerfilUsuario.ADMIN,a); var adminB = usuario("admin-b",PerfilUsuario.ADMIN,b);
        String rota = "/api/admin/empresa/instrucoes-ia";
        http.perform(put(rota).header("Authorization",bearer(adminA)).contentType("application/json")
                .content("{\"instrucoesIa\":\"Processo principal: atendimento de pedidos.\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.empresaId").value(a.getId().intValue()));
        http.perform(get(rota).header("Authorization",bearer(adminA))).andExpect(status().isOk())
                .andExpect(jsonPath("$.instrucoesIa").value("Processo principal: atendimento de pedidos."));
        http.perform(get(rota).header("Authorization",bearer(adminB))).andExpect(status().isOk())
                .andExpect(jsonPath("$.instrucoesIa").isEmpty());
        for (PerfilUsuario papel : new PerfilUsuario[]{PerfilUsuario.SUPORTE,PerfilUsuario.CLIENTE,PerfilUsuario.SUPER_ADMIN}) {
            var u = usuario("negado-" + papel,papel,papel == PerfilUsuario.SUPER_ADMIN ? null : a);
            http.perform(put(rota).header("Authorization",bearer(u)).contentType("application/json")
                    .content("{\"instrucoesIa\":\"Outro texto\"}")).andExpect(status().isForbidden());
            http.perform(get("/api/admin/empresa/politicas-sla").header("Authorization",bearer(u))).andExpect(status().isForbidden());
        }
        http.perform(put(rota).header("Authorization",bearer(adminA)).contentType("application/json")
                .content("{\"instrucoesIa\":\"" + "x".repeat(6001) + "\"}")).andExpect(status().isBadRequest());
        http.perform(put(rota).header("Authorization",bearer(adminA)).contentType("application/json")
                .content("{\"instrucoesIa\":\"   \"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.instrucoesIa").isEmpty());
    }

    @Test
    void configuraERestauraSlaSemAlterarChamadosExistentes() throws Exception {
        var a = empresa("00000000000303"); var b = empresa("00000000000304");
        var adminA = usuario("admin-a",PerfilUsuario.ADMIN,a); var adminB = usuario("admin-b",PerfilUsuario.ADMIN,b);
        var c = chamado(usuario("cliente-a",PerfilUsuario.CLIENTE,a),a);
        var prazoAnterior = c.getAbertoEm().plusMinutes(400);
        c.setPrazoResolucao(prazoAnterior); chamados.saveAndFlush(c);
        String rota="/api/admin/empresa/politicas-sla/ALTA";
        http.perform(put(rota).header("Authorization",bearer(adminA)).contentType("application/json")
                .content("{\"minutosPrimeiraResposta\":15,\"minutosResolucao\":90}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.personalizada").value(true));
        assertEquals(prazoAnterior,chamados.findById(c.getId()).orElseThrow().getPrazoResolucao());
        http.perform(get("/api/admin/empresa/politicas-sla").header("Authorization",bearer(adminB)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.prioridade=='ALTA')].minutosResolucao").value(org.hamcrest.Matchers.contains(240)));
        for (String corpo : new String[]{"{}", "{\"minutosPrimeiraResposta\":0,\"minutosResolucao\":90}",
                "{\"minutosPrimeiraResposta\":91,\"minutosResolucao\":90}", "{\"minutosPrimeiraResposta\":10,\"minutosResolucao\":525601}"}) {
            http.perform(put(rota).header("Authorization",bearer(adminA)).contentType("application/json").content(corpo))
                    .andExpect(status().isBadRequest());
        }
        http.perform(put("/api/admin/empresa/politicas-sla/MELHORIA").header("Authorization",bearer(adminA))
                .contentType("application/json").content("{\"minutosPrimeiraResposta\":10,\"minutosResolucao\":90}"))
                .andExpect(status().isBadRequest());
        http.perform(delete(rota).header("Authorization",bearer(adminA))).andExpect(status().isOk())
                .andExpect(jsonPath("$.personalizada").value(false)).andExpect(jsonPath("$.minutosResolucao").value(240));
    }

    @Test
    void aberturaEReclassificacaoUtilizamSlaDaEmpresa() throws Exception {
        var a=empresa("00000000000305"); var admin=usuario("admin-a",PerfilUsuario.ADMIN,a);
        var cliente=usuario("cliente-a",PerfilUsuario.CLIENTE,a);
        var suporte=usuario("suporte-a",PerfilUsuario.SUPORTE,a);
        http.perform(put("/api/admin/empresa/politicas-sla/ALTA").header("Authorization",bearer(admin))
                .contentType("application/json").content("{\"minutosPrimeiraResposta\":15,\"minutosResolucao\":75}")).andExpect(status().isOk());
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(com.cobyte.api.dto.ContextoTriagemEmpresa.class)))
                .thenReturn(Optional.of(new com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse(
                        com.cobyte.api.model.enums.Prioridade.ALTA,com.cobyte.api.model.enums.CategoriaChamado.ERRO_FUNCIONAL,"Análise de teste")));
        var json=new MockMultipartFile("chamado","chamado.json","application/json",
                "{\"titulo\":\"Falha técnica\",\"descricao\":\"Operação essencial bloqueada\"}".getBytes(StandardCharsets.UTF_8));
        var arquivo=new MockMultipartFile("arquivos","evidencia.pdf","application/pdf","%PDF-1.7".getBytes(StandardCharsets.UTF_8));
        http.perform(multipart("/api/chamados").file(json).file(arquivo).header("Authorization",bearer(cliente)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.triagemStatus").value("PENDENTE"));
        filaTriagem.processarProximaTriagem();
        var c=chamados.findBySolicitanteIdAndEmpresaIdOrderByAbertoEmDesc(cliente.getId(),a.getId()).get(0);
        assertEquals(c.getAbertoEm().plusMinutes(75),c.getPrazoResolucao());
        assertEquals(c.getAbertoEm().plusMinutes(15),c.getPrazoPrimeiraResposta());
        c.adicionarTecnico(suporte); c.setStatus(StatusChamado.EM_ANALISE); c.setCategoria(null); c.setPrioridade(null); chamados.saveAndFlush(c);
        http.perform(post("/api/chamados/" + c.getIdPublico() + "/reclassificar-ia").header("Authorization",bearer(suporte)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.slaMetaMinutos").value(75));
        assertEquals(c.getAbertoEm().plusMinutes(75),c.getPrazoResolucao());
    }

    @Test
    void alteracaoManualRecalculaSlaPelaPoliticaDaEmpresa() throws Exception {
        var a=empresa("00000000000306"); var admin=usuario("admin-a",PerfilUsuario.ADMIN,a);
        var c=chamado(usuario("cliente-a",PerfilUsuario.CLIENTE,a),a);
        var suporte=usuario("suporte-a",PerfilUsuario.SUPORTE,a);
        c.adicionarTecnico(suporte); c.setStatus(StatusChamado.EM_ANALISE); c.setPrioridade(com.cobyte.api.model.enums.Prioridade.MEDIA);
        http.perform(put("/api/admin/empresa/politicas-sla/ALTA").header("Authorization",bearer(admin))
                .contentType("application/json").content("{\"minutosPrimeiraResposta\":20,\"minutosResolucao\":100}")).andExpect(status().isOk());
        http.perform(patch("/api/chamados/" + c.getIdPublico() + "/prioridade").header("Authorization",bearer(suporte))
                .contentType("application/json").content("{\"novaPrioridade\":\"ALTA\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.slaMetaMinutos").value(100));
        assertEquals(c.getAbertoEm().plusMinutes(100),c.getPrazoResolucao());
        assertEquals(c.getAbertoEm().plusMinutes(20),c.getPrazoPrimeiraResposta());
        http.perform(patch("/api/chamados/" + c.getIdPublico() + "/prioridade").header("Authorization",bearer(suporte))
                .contentType("application/json").content("{\"novaPrioridade\":\"MELHORIA\"}")).andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertNull(c.getPrazoResolucao());
        org.junit.jupiter.api.Assertions.assertNull(c.getPrazoPrimeiraResposta());
    }

    @Test
    void adminGerenciaEquipeSemCriarAdministradoresOuAlterarOutraEmpresa() throws Exception {
        var a=empresa("00000000000307"); var b=empresa("00000000000308");
        var adminA=usuario("admin-a",PerfilUsuario.ADMIN,a); var adminB=usuario("admin-b",PerfilUsuario.ADMIN,b);
        http.perform(post("/api/admin/usuarios").header("Authorization",bearer(adminA)).contentType("application/json")
                .content("{\"nome\":\"Novo suporte\",\"email\":\"equipe@teste.com\",\"senha\":\"SenhaSegura123\",\"perfil\":\"SUPORTE\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.empresaId").value(a.getId().intValue()))
                .andExpect(jsonPath("$.aprovado").value(true));
        var u=usuarios.findByEmailIgnoreCase("equipe@teste.com").orElseThrow();
        String token=bearer(u);
        http.perform(patch("/api/admin/usuarios/" + u.getId() + "/acesso").header("Authorization",bearer(adminB))
                .contentType("application/json").content("{\"ativo\":false}")).andExpect(status().isForbidden());
        http.perform(patch("/api/admin/usuarios/" + u.getId()).header("Authorization",bearer(adminA))
                .contentType("application/json").content("{\"perfil\":\"ADMIN\",\"empresaId\":" + a.getId() + "}")).andExpect(status().isForbidden());
        http.perform(patch("/api/admin/usuarios/" + u.getId() + "/acesso").header("Authorization",bearer(adminA))
                .contentType("application/json").content("{\"ativo\":false}")).andExpect(status().isOk());
        http.perform(get("/api/auth/me").header("Authorization",token)).andExpect(status().isUnauthorized());
        http.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"equipe@teste.com\",\"senha\":\"SenhaSegura123\"}")).andExpect(status().isForbidden());
        http.perform(patch("/api/admin/usuarios/" + u.getId() + "/acesso").header("Authorization",bearer(adminA))
                .contentType("application/json").content("{\"ativo\":true}")).andExpect(status().isOk());
        http.perform(post("/api/auth/login").contentType("application/json")
                .content("{\"email\":\"equipe@teste.com\",\"senha\":\"SenhaSegura123\"}")).andExpect(status().isOk());
        http.perform(post("/api/admin/usuarios").header("Authorization",bearer(adminA)).contentType("application/json")
                .content("{\"nome\":\"Admin indevido\",\"email\":\"indevido@teste.com\",\"senha\":\"SenhaSegura123\",\"perfil\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void aberturasEncaminhamSomenteContextoDaEmpresaDoSolicitante() throws Exception {
        var a = empresa("00000000000401"); var b = empresa("00000000000402");
        a.setInstrucoesIa("Processo essencial: liquidação financeira.");
        b.setInstrucoesIa("Relatórios auxiliares com alternativa manual.");
        empresas.saveAllAndFlush(java.util.List.of(a, b));
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class))).thenAnswer(inv -> {
            ContextoTriagemEmpresa contexto = inv.getArgument(2);
            var prioridade = contexto.empresaId().equals(a.getId())
                    ? com.cobyte.api.model.enums.Prioridade.ALTA : com.cobyte.api.model.enums.Prioridade.MEDIA;
            return Optional.of(new com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse(prioridade,
                    com.cobyte.api.model.enums.CategoriaChamado.ERRO_FUNCIONAL, "Classificação contextual de teste."));
        });
        for (var e : new Empresa[]{a, b}) {
            var autor = usuario("cliente-contexto-" + e.getId(), PerfilUsuario.CLIENTE, e);
            abrirChamadoContextual(autor);
            entidades.flush();
            entidades.clear();
            var c = chamados.findBySolicitanteIdAndEmpresaIdOrderByAbertoEmDesc(autor.getId(), e.getId()).get(0);
            var ia = classificacoes.findByChamadoId(c.getId()).orElseThrow();
            var contexto = ContextoTriagemEmpresa.from(e);
            assertEquals(contexto.versao(), ia.getVersaoContextoEmpresa());
            assertEquals(contexto.resumo(), ia.getResumoContextoEmpresa());
            assertEquals(ClassificadorIaService.VERSAO_PROMPT, ia.getVersaoPrompt());
            var outra = e.getId().equals(a.getId()) ? b : a;
            org.junit.jupiter.api.Assertions.assertFalse(ia.getResumoContextoEmpresa().contains(outra.getInstrucoesIa()));
        }
        var captor = org.mockito.ArgumentCaptor.forClass(ContextoTriagemEmpresa.class);
        org.mockito.Mockito.verify(classificador, org.mockito.Mockito.times(2)).classificar(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(), captor.capture());
        assertEquals(java.util.List.of(a.getId(), b.getId()), captor.getAllValues().stream().map(ContextoTriagemEmpresa::empresaId).toList());
    }

    @Test
    void aberturaPreservaSnapshotDoInicioMesmoComMudancaDasInstrucoesDuranteInferencia() throws Exception {
        var a = empresa("00000000000403");
        a.setInstrucoesIa("Diretrizes vigentes no início."); empresas.saveAndFlush(a);
        var original = ContextoTriagemEmpresa.from(a);
        var cliente = usuario("cliente-snapshot", PerfilUsuario.CLIENTE, a);
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class))).thenAnswer(inv -> {
            assertEquals(original, inv.getArgument(2));
            a.setInstrucoesIa("Diretrizes alteradas durante a inferência."); empresas.saveAndFlush(a);
            return Optional.of(new com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse(null, null,
                    "[Emergência] IA indisponível; confirmar classificação."));
        });
        abrirChamadoContextual(cliente);
        var c = chamados.findBySolicitanteIdAndEmpresaIdOrderByAbertoEmDesc(cliente.getId(), a.getId()).get(0);
        var ia = classificacoes.findByChamadoId(c.getId()).orElseThrow();
        assertEquals(original.versao(), ia.getVersaoContextoEmpresa());
        assertEquals(original.resumo(), ia.getResumoContextoEmpresa());
        assertNotEquals(ContextoTriagemEmpresa.from(a).versao(), ia.getVersaoContextoEmpresa());
        org.junit.jupiter.api.Assertions.assertNull(c.getPrioridade());
    }

    @Test
    void reclassificacaoRenovaContextoSemApagarDecisaoHumanaENegaEmpresaExterna() throws Exception {
        var a = empresa("00000000000404"); var b = empresa("00000000000405");
        a.setInstrucoesIa("Contexto antigo.");
        var cliente = usuario("cliente-triagem", PerfilUsuario.CLIENTE, a);
        var c = chamado(cliente, a); c.setStatus(StatusChamado.EM_ANALISE);
        c.setPrioridade(com.cobyte.api.model.enums.Prioridade.BAIXA);
        c.setCategoria(com.cobyte.api.model.enums.CategoriaChamado.ERRO_FUNCIONAL);
        chamados.saveAndFlush(c);
        var ia = classificacoes.saveAndFlush(com.cobyte.api.model.entity.ClassificacaoIa.builder().chamado(c)
                .prioridadeFinal(com.cobyte.api.model.enums.Prioridade.BAIXA)
                .versaoContextoEmpresa(ContextoTriagemEmpresa.from(a).versao()).build());
        var antiga = ia.getVersaoContextoEmpresa();
        a.setInstrucoesIa("Contexto atualizado para esta empresa."); empresas.saveAndFlush(a);
        var novo = ContextoTriagemEmpresa.from(a);
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(novo))).thenReturn(Optional.of(
                    new com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse(
                            com.cobyte.api.model.enums.Prioridade.ALTA, com.cobyte.api.model.enums.CategoriaChamado.ERRO_FUNCIONAL,
                            "Nova sugestão contextual.")));
        String rota = "/api/chamados/" + c.getIdPublico() + "/reclassificar-ia";
        for (var papel : new PerfilUsuario[]{PerfilUsuario.ADMIN, PerfilUsuario.SUPORTE}) {
            http.perform(post(rota).header("Authorization", bearer(usuario("externo-" + papel, papel, b))))
                    .andExpect(status().isForbidden());
        }
        org.mockito.Mockito.verifyNoInteractions(classificador);
        var suporte = usuario("suporte-contexto", PerfilUsuario.SUPORTE, a);
        c.adicionarTecnico(suporte); chamados.saveAndFlush(c);
        http.perform(post(rota).header("Authorization", bearer(suporte))).andExpect(status().isOk());
        assertEquals(com.cobyte.api.model.enums.Prioridade.BAIXA, c.getPrioridade());
        assertEquals(com.cobyte.api.model.enums.Prioridade.BAIXA, ia.getPrioridadeFinal());
        assertEquals(com.cobyte.api.model.enums.Prioridade.ALTA, ia.getPrioridadeSugerida());
        assertEquals(novo.versao(), ia.getVersaoContextoEmpresa());
        assertNotEquals(antiga, ia.getVersaoContextoEmpresa());
        assertEquals(novo.resumo(), ia.getResumoContextoEmpresa());
        assertEquals(ClassificadorIaService.VERSAO_PROMPT, ia.getVersaoPrompt());
        // Inferência sem resultado não substitui a última sugestão nem seu snapshot.
        a.setInstrucoesIa("Configuração posterior sem inferência válida."); empresas.saveAndFlush(a);
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(ContextoTriagemEmpresa.from(a)))).thenReturn(Optional.empty());
        http.perform(post(rota).header("Authorization", bearer(suporte))).andExpect(status().isServiceUnavailable());
        assertEquals(novo.versao(), ia.getVersaoContextoEmpresa());
        assertEquals(novo.resumo(), ia.getResumoContextoEmpresa());
    }

    @Test
    void cancelamentoAutomaticoTambemRegistraContextoERegistrosLegadosContinuamLegiveis() throws Exception {
        var a = empresa("00000000000406"); var autor = usuario("cliente-cancelamento", PerfilUsuario.CLIENTE, a);
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class))).thenReturn(Optional.of(
                    new com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse(null, null, "Fora do suporte.",
                            null, null, null, true, "Relato estritamente pessoal e sem solicitação técnica.")));
        abrirChamadoContextual(autor);
        var c = chamados.findBySolicitanteIdAndEmpresaIdOrderByAbertoEmDesc(autor.getId(), a.getId()).get(0);
        assertEquals(StatusChamado.CANCELADO, c.getStatus());
        var ia = classificacoes.findByChamadoId(c.getId()).orElseThrow();
        assertEquals(ContextoTriagemEmpresa.from(a).versao(), ia.getVersaoContextoEmpresa());
        var legado = chamados.saveAndFlush(Chamado.builder().protocolo("LAB-LEGADO-CONTEXTO")
                .titulo("Registro legado").descricao("Descrição de teste").solicitante(autor).empresa(a).build());
        classificacoes.saveAndFlush(com.cobyte.api.model.entity.ClassificacaoIa.builder().chamado(legado)
                .justificativa("Análise anterior ao contexto.").build());
        http.perform(get("/api/chamados/" + legado.getIdPublico() + "/classificacao-ia")
                .header("Authorization", bearer(usuario("suporte-legado", PerfilUsuario.SUPORTE, a))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.justificativaIa").value("Análise anterior ao contexto."));
    }

    @Test
    void reclassificacaoRevalidaEmpresaDoOperadorDepoisDaInferencia() throws Exception {
        var a = empresa("00000000000407"); var b = empresa("00000000000408");
        var suporte = usuario("suporte-race", PerfilUsuario.SUPORTE, a);
        var c = chamado(usuario("cliente-race", PerfilUsuario.CLIENTE, a), a);
        c.adicionarTecnico(suporte); c.setStatus(StatusChamado.EM_ANALISE); chamados.saveAndFlush(c);
        var ia = classificacoes.saveAndFlush(com.cobyte.api.model.entity.ClassificacaoIa.builder().chamado(c)
                .justificativa("Análise anterior preservada.").build());
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class))).thenAnswer(inv -> {
            suporte.setEmpresa(b); usuarios.saveAndFlush(suporte);
            return Optional.of(new com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse(null, null, "Nova análise."));
        });
        http.perform(post("/api/chamados/" + c.getIdPublico() + "/reclassificar-ia")
                .header("Authorization", bearer(suporte))).andExpect(status().isForbidden());
        assertEquals("Análise anterior preservada.", ia.getJustificativa());
        org.junit.jupiter.api.Assertions.assertNull(ia.getVersaoContextoEmpresa());
    }

    private void abrirChamadoContextual(Usuario autor) throws Exception {
        var dados = new MockMultipartFile("chamado", "chamado.json", "application/json",
                "{\"titulo\":\"Exportação\",\"descricao\":\"Erro ao exportar arquivo na tela.\"}".getBytes(StandardCharsets.UTF_8));
        var arquivo = new MockMultipartFile("arquivos", "evidencia.pdf", "application/pdf",
                "%PDF-1.7".getBytes(StandardCharsets.UTF_8));
        http.perform(multipart("/api/chamados").file(dados).file(arquivo).header("Authorization", bearer(autor)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.triagemStatus").value("PENDENTE"));
        filaTriagem.processarProximaTriagem();
    }

    @Test
    void aberturaRetornaAntesDaIaETarefaPersisteParaRetomada() throws Exception {
        var e=empresa("00000000000501"); var cliente=usuario("fila-cliente",PerfilUsuario.CLIENTE,e);
        var c=abrirSemProcessar(cliente);
        org.mockito.Mockito.verifyNoInteractions(classificador);
        assertEquals("PENDENTE",c.getTriagemStatus());
        assertEquals(1,anexos.findAll().stream().filter(a -> a.getChamado().getId().equals(c.getId())).count());
        // Simula queda após a reserva: outra instância deve retomar quando a reserva expirar.
        c.setTriagemStatus("PROCESSANDO"); c.setTriagemTentativas(1);
        c.setTriagemToken("worker-interrompido"); c.setTriagemLeaseAte(java.time.LocalDateTime.now().minusMinutes(1));
        chamados.saveAndFlush(c); entidades.clear();
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class))).thenReturn(Optional.empty());
        filaTriagem.processarProximaTriagem(); entidades.flush(); entidades.clear();
        var finalizado=chamados.findById(c.getId()).orElseThrow();
        assertEquals("CONCLUIDA",finalizado.getTriagemStatus());
        assertEquals(2,finalizado.getTriagemTentativas());
        org.junit.jupiter.api.Assertions.assertNull(finalizado.getTriagemToken());
        org.junit.jupiter.api.Assertions.assertTrue(classificacoes.findByChamadoId(c.getId()).isPresent());
    }

    @Test
    void resultadoDaFilaNaoSobrescreveDecisaoHumanaDuranteInferencia() throws Exception {
        var e=empresa("00000000000502"); var cliente=usuario("fila-humano",PerfilUsuario.CLIENTE,e);
        var c=abrirSemProcessar(cliente);
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class))).thenAnswer(inv -> {
                c.setPrioridade(com.cobyte.api.model.enums.Prioridade.BAIXA);
                c.setCategoria(com.cobyte.api.model.enums.CategoriaChamado.ACESSO);
                chamados.saveAndFlush(c);
                return Optional.of(new com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse(
                    com.cobyte.api.model.enums.Prioridade.ALTA,com.cobyte.api.model.enums.CategoriaChamado.ERRO_FUNCIONAL,"Resposta atrasada"));
            });
        filaTriagem.processarProximaTriagem();
        assertEquals("DISPENSADA",c.getTriagemStatus());
        assertEquals(com.cobyte.api.model.enums.Prioridade.BAIXA,c.getPrioridade());
        assertEquals(com.cobyte.api.model.enums.CategoriaChamado.ACESSO,c.getCategoria());
        org.junit.jupiter.api.Assertions.assertTrue(classificacoes.findByChamadoId(c.getId()).isEmpty());
    }

    @Test
    void tarefaComFalhasTemTentativasLimitadasESemPerdaDoChamado() throws Exception {
        var e=empresa("00000000000503"); var cliente=usuario("fila-falha",PerfilUsuario.CLIENTE,e);
        var c=abrirSemProcessar(cliente);
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class))).thenThrow(new IllegalStateException("Falha sintética"));
        for(int i=0;i<3;i++) {
            c.setTriagemDisponivelEm(java.time.LocalDateTime.now().minusSeconds(1)); chamados.saveAndFlush(c);
            filaTriagem.processarProximaTriagem();
        }
        assertEquals("FALHOU",c.getTriagemStatus());
        assertEquals(1,notificacoes.findAll().stream().filter(n -> n.getTipo().equals("TRIAGEM_FALHOU")).count());
        assertEquals(3,c.getTriagemTentativas());
        org.junit.jupiter.api.Assertions.assertFalse(filaTriagem.processarProximaTriagem());
        org.junit.jupiter.api.Assertions.assertTrue(chamados.existsById(c.getId()));
        org.junit.jupiter.api.Assertions.assertNull(c.getPrioridade());
    }

    @Test
    void tokenDeOutraReservaImpedeResultadoAtrasado() throws Exception {
        var e=empresa("00000000000504"); var cliente=usuario("fila-reserva",PerfilUsuario.CLIENTE,e);
        var c=abrirSemProcessar(cliente);
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class))).thenAnswer(inv -> {
                // Simula outra instância assumindo a tarefa após uma reserva expirada.
                c.setTriagemToken("nova-reserva"); chamados.saveAndFlush(c);
                return Optional.of(new com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse(
                    com.cobyte.api.model.enums.Prioridade.ALTA,com.cobyte.api.model.enums.CategoriaChamado.ERRO_FUNCIONAL,"Resposta antiga"));
            });
        filaTriagem.processarProximaTriagem();
        assertEquals("nova-reserva",c.getTriagemToken());
        assertEquals("PROCESSANDO",c.getTriagemStatus());
        org.junit.jupiter.api.Assertions.assertNull(c.getPrioridade());
        org.junit.jupiter.api.Assertions.assertTrue(classificacoes.findByChamadoId(c.getId()).isEmpty());
    }

    @Test
    void triagemNotificaSolicitanteUmaVezSemVazarParaOutrosUsuarios() throws Exception {
        var e=empresa("00000000000511"); var cliente=usuario("aviso-triagem",PerfilUsuario.CLIENTE,e);
        var colega=usuario("colega-aviso",PerfilUsuario.CLIENTE,e);
        var externo=usuario("externo-aviso",PerfilUsuario.CLIENTE,empresa("00000000000512"));
        var c=abrirSemProcessar(cliente);
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class))).thenReturn(Optional.of(
                new com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse(com.cobyte.api.model.enums.Prioridade.ALTA,
                    com.cobyte.api.model.enums.CategoriaChamado.ERRO_FUNCIONAL,"Classificação confirmada")));
        filaTriagem.processarProximaTriagem();
        org.junit.jupiter.api.Assertions.assertFalse(filaTriagem.processarProximaTriagem());
        var avisos=notificacoes.findAll().stream().filter(n -> n.getTipo().startsWith("TRIAGEM_")).toList();
        assertEquals(1,avisos.size()); assertEquals("TRIAGEM_CONCLUIDA",avisos.get(0).getTipo());
        assertEquals(cliente.getId(),avisos.get(0).getUsuario().getId());
        assertEquals(c.getId(),avisos.get(0).getChamado().getId());
        org.junit.jupiter.api.Assertions.assertTrue(avisos.get(0).getMensagem().contains(c.getProtocolo()));
        http.perform(get("/api/notificacoes").param("filtro","chamados").header("Authorization",bearer(cliente)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("content[?(@.tipo=='TRIAGEM_CONCLUIDA')].chamadoId")
                .value(org.hamcrest.Matchers.hasItem(c.getIdPublico().toString())));
        for(var outro:java.util.List.of(colega,externo))
            http.perform(get("/api/notificacoes").header("Authorization",bearer(outro)))
                .andExpect(status().isOk()).andExpect(jsonPath("content[?(@.tipo=='TRIAGEM_CONCLUIDA')]").isEmpty());
    }

    @Test
    void triagemParcialGeraAvisoDeRevisaoEPreservaPreferenciaDoCliente() throws Exception {
        var e=empresa("00000000000513"); var cliente=usuario("aviso-revisao",PerfilUsuario.CLIENTE,e);
        var c=abrirSemProcessar(cliente);
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class))).thenReturn(Optional.empty());
        filaTriagem.processarProximaTriagem();
        assertEquals(1,notificacoes.findAll().stream().filter(n -> n.getTipo().equals("TRIAGEM_REVISAO")).count());
        cliente.setPreferenciasNotificacao(java.util.Map.of("alteracoesStatus",false)); usuarios.saveAndFlush(cliente);
        var segundo=abrirSemProcessar(cliente);
        filaTriagem.processarProximaTriagem();
        assertEquals("CONCLUIDA",segundo.getTriagemStatus());
        assertEquals(1,notificacoes.findAll().stream().filter(n -> n.getTipo().startsWith("TRIAGEM_")).count());
        assertEquals("CONCLUIDA",c.getTriagemStatus());
    }

    @Test
    void cancelamentoPelaTriagemEmiteUmUnicoAvisoComMotivo() throws Exception {
        var e=empresa("00000000000514"); var cliente=usuario("aviso-cancelado",PerfilUsuario.CLIENTE,e);
        var c=abrirSemProcessar(cliente);
        when(classificador.classificar(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.any(ContextoTriagemEmpresa.class))).thenReturn(Optional.of(
                new com.cobyte.api.dto.response.ClassificacaoIaResultadoReponse(null,null,"Relato fora do escopo",null,null,null,true,
                    "O relato não corresponde a uma solicitação de suporte da empresa.")));
        filaTriagem.processarProximaTriagem();
        filaTriagem.processarProximaTriagem();
        assertEquals(StatusChamado.CANCELADO,c.getStatus());
        var avisos=notificacoes.findAll().stream().filter(n -> n.getTipo().startsWith("TRIAGEM_")).toList();
        assertEquals(1,avisos.size());
        assertEquals("TRIAGEM_CANCELADA",avisos.get(0).getTipo());
        org.junit.jupiter.api.Assertions.assertTrue(avisos.get(0).getMensagem().contains("não corresponde"));
    }


    @Test
    void resumoIncluiSomenteStatusDaEmpresaSemObservacoesPrivadas() throws Exception {
        var empresaA=empresa("00000000000601");
        var cliente=usuario("hist-mensal-cliente",PerfilUsuario.CLIENTE,empresaA);
        var suporte=usuario("hist-mensal-suporte",PerfilUsuario.SUPORTE,empresaA);
        var chamadoA=chamado(cliente,empresaA);
        var outra=empresa("00000000000602");
        var externo=usuario("hist-mensal-externo",PerfilUsuario.CLIENTE,outra);
        var chamadoB=chamados.saveAndFlush(Chamado.builder().protocolo("COB-HIST-EXTERNO")
            .titulo("Outro chamado").descricao("Outro relato").solicitante(externo).empresa(outra).build());
        for(var c:java.util.List.of(chamadoA,chamadoB)) {
            entidades.persist(com.cobyte.api.model.entity.HistoricoChamado.builder()
                .chamado(c).valorAnterior("EM_ATENDIMENTO").valorNovo("RESOLVIDO")
                .observacao("Observacao privada que nao deve ser exportada")
                .alteradoEm(java.time.LocalDateTime.of(2026,2,1,10,0)).build());
            entidades.persist(com.cobyte.api.model.entity.HistoricoChamado.builder()
                .chamado(c).valorAnterior("RESOLVIDO").valorNovo("EM_ATENDIMENTO")
                .alteradoEm(java.time.LocalDateTime.of(2026,3,1,10,0)).build());
        }
        entidades.persist(com.cobyte.api.model.entity.HistoricoChamado.builder()
            .chamado(chamadoA).valorAnterior("MEDIA").valorNovo("ALTA")
            .alteradoEm(java.time.LocalDateTime.of(2026,1,1,10,0)).build());
        entidades.flush();
        http.perform(get("/api/chamados/resumo-listagem").header("Authorization",bearer(suporte)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].historicoStatus.length()").value(2))
            .andExpect(jsonPath("$[0].historicoStatus[0].status").value("RESOLVIDO"))
            .andExpect(jsonPath("$[0].historicoStatus[1].anterior").value("RESOLVIDO"))
            .andExpect(jsonPath("$[0].historicoStatus[0].observacao").doesNotExist());
    }

    private Chamado abrirSemProcessar(Usuario cliente) throws Exception {
        var dados=new MockMultipartFile("chamado","chamado.json","application/json",
            "{\"titulo\":\"Falha técnica\",\"descricao\":\"Não consigo salvar a operação\"}".getBytes(StandardCharsets.UTF_8));
        var arquivo=new MockMultipartFile("arquivos","evidencia.pdf","application/pdf","%PDF-1.7".getBytes(StandardCharsets.UTF_8));
        http.perform(multipart("/api/chamados").file(dados).file(arquivo).header("Authorization",bearer(cliente)))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.triagemStatus").value("PENDENTE"))
            .andExpect(jsonPath("$.prioridade").doesNotExist());
        return chamados.findBySolicitanteIdAndEmpresaIdOrderByAbertoEmDesc(cliente.getId(),cliente.getEmpresa().getId()).get(0);
    }

    private Empresa empresa(String cnpj) {
        return empresas.saveAndFlush(Empresa.builder().nome("Empresa de teste").cnpj(cnpj).build());
    }

    private Usuario usuario(String nome, PerfilUsuario perfil, Empresa empresa) {
        return usuarios.saveAndFlush(Usuario.builder().nome(nome).email(nome + "@example.com")
                .senhaHash("valor-sintetico").perfil(perfil).empresa(perfil == PerfilUsuario.SUPER_ADMIN ? null : empresa != null ? empresa : empresas.findAll().stream().findFirst().orElseGet(() -> empresa("99999999999999")))
                .aprovado(!nome.equals("pendente")).build());
    }

    private Chamado chamado(Usuario autor, Empresa empresa) {
        return chamados.saveAndFlush(Chamado.builder().protocolo("LAB-TESTE-0001").titulo("Chamado de teste")
                .descricao("Descrição sintética para validar autorização").solicitante(autor).empresa(empresa).build());
    }
}
