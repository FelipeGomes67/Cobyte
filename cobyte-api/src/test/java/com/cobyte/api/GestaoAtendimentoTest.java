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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "cobyte.jwt.secret=chave-sintetica-exclusiva-testes-gestao",
    "spring.datasource.url=jdbc:h2:mem:gestao-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.cobyte.api.support.CapturaSql"
})
@AutoConfigureMockMvc @Transactional
class GestaoAtendimentoTest {
    @Autowired MockMvc http;
    @Autowired EmpresaRepository empresas;
    @Autowired UsuarioRepository usuarios;
    @Autowired ChamadoRepository chamados;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean RegistroAuditoriaRepository auditoria;
    @Autowired TokenService tokens;
    @Autowired ObjectMapper json;
    @Autowired EntityManager em;
    @Autowired AuditoriaService gravador;
    @Autowired ChamadoService fluxo;
    @Autowired org.springframework.transaction.PlatformTransactionManager transacoes;
    @MockitoBean ClassificadorIaService classificador;
    @MockitoBean TranscricaoService transcricao;
    @Autowired AlertasChamadoService alertas;
    @Autowired NotificacaoRepository notificacoes;

    @Test void alertaCriticoVaiSomenteParaSuporteDaEmpresa() {
        var empresa = empresa();
        var suporte = usuario(PerfilUsuario.SUPORTE, empresa);
        var outroSuporte = usuario(PerfilUsuario.SUPORTE, empresa);
        var admin = usuario(PerfilUsuario.ADMIN, empresa);
        var externo = usuario(PerfilUsuario.SUPORTE, empresa());
        var pendente = usuario(PerfilUsuario.SUPORTE, empresa);
        pendente.setAprovado(false); usuarios.saveAndFlush(pendente);
        var c = chamado(empresa, suporte, 5, "Atendimento");
        c.setStatus(StatusChamado.ABERTO); c.setPrioridade(Prioridade.CRITICA);
        c.setPrazoResolucao(LocalDateTime.now().plusHours(4));
        chamados.saveAndFlush(c);

        alertas.verificar();
        for (var tecnico : List.of(suporte, outroSuporte)) {
            assertEquals(1, notificacoes.filtrar(tecnico.getId(), "alertas", org.springframework.data.domain.PageRequest.of(0, 20)).getTotalElements());
        }
        for (var excluido : List.of(c.getSolicitante(), admin, externo, pendente)) {
            assertEquals(0, notificacoes.countByUsuarioIdAndLidaFalse(excluido.getId()));
        }
        alertas.verificar();
        assertEquals(1, notificacoes.countByUsuarioIdAndLidaFalse(suporte.getId()));
    }

    @Test void alertaCriticoLegadoNaoApareceNemContaParaClienteOuAdmin() {
        var e = empresa();
        for (var perfil : List.of(PerfilUsuario.CLIENTE, PerfilUsuario.ADMIN, PerfilUsuario.SUPORTE)) {
            var u = usuario(perfil, e);
            var n = notificacoes.saveAndFlush(Notificacao.builder().usuario(u).tipo("CHAMADO_CRITICO")
                    .titulo("Alerta legado").mensagem("Crítico").build());
            notificacoes.saveAndFlush(Notificacao.builder().usuario(u).tipo("STATUS")
                    .titulo("Status atualizado").mensagem("Atualização").build());
            long esperado = perfil == PerfilUsuario.SUPORTE ? 2 : 1;
            assertEquals(esperado, notificacoes.contarNaoLidasVisiveis(u.getId()));
            for (String filtro : List.of("todas", "nao-lidas")) {
                assertEquals(esperado, notificacoes.filtrar(u.getId(), filtro, org.springframework.data.domain.PageRequest.of(0, 20)).getTotalElements());
            }
            assertEquals(perfil == PerfilUsuario.SUPORTE, notificacoes.findByIdAndUsuarioId(n.getId(), u.getId()).isPresent());
        }
    }

    @Test void somenteAdminLocalAprovadoPodeConsultarAsTresRotas() throws Exception {
        var e = empresa();
        for (String rota : List.of("/api/admin/avaliacoes", "/api/admin/suportes/desempenho", "/api/admin/auditoria")) {
            http.perform(get(rota)).andExpect(status().isUnauthorized());
            for (var perfil : List.of(PerfilUsuario.CLIENTE, PerfilUsuario.SUPORTE, PerfilUsuario.SUPER_ADMIN)) {
                var u = usuario(perfil, perfil == PerfilUsuario.SUPER_ADMIN ? null : e);
                http.perform(get(rota).header("Authorization", bearer(u))).andExpect(status().isForbidden());
            }
            var pendente = usuario(PerfilUsuario.ADMIN, e);
            pendente.setAprovado(false); usuarios.saveAndFlush(pendente);
            http.perform(get(rota).header("Authorization", bearer(pendente))).andExpect(status().isForbidden());
        }
    }

    @Test void avaliacoesEConsolidadoIsolamEmpresaESemDuplicarTecnico() throws Exception {
        var a = empresa(); var b = empresa();
        var admin = usuario(PerfilUsuario.ADMIN, a);
        var tecnico = usuario(PerfilUsuario.SUPORTE, a); tecnico.setNome("Ana"); usuarios.save(tecnico);
        var segundo = usuario(PerfilUsuario.SUPORTE, a); segundo.setNome("Bruno"); usuarios.save(segundo);
        var semNota = usuario(PerfilUsuario.SUPORTE, a); semNota.setNome("Carla"); usuarios.save(semNota);
        var externo = usuario(PerfilUsuario.SUPORTE, b);
        var c = chamado(a, tecnico, 5, "Atendimento excelente"); c.adicionarTecnico(segundo); chamados.saveAndFlush(c);
        chamado(a, tecnico, 3, "Pode melhorar");
        chamado(b, externo, 1, "COMENTARIO_EMPRESA_B");

        http.perform(get("/api/admin/avaliacoes").param("empresaId", b.getId().toString()).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(2))
                .andExpect(jsonPath("content[0].chamadoId").exists()).andExpect(jsonPath("content[0].solicitante").exists())
                .andExpect(jsonPath("content[?(@.comentario == 'COMENTARIO_EMPRESA_B')]").isEmpty());
        http.perform(get("/api/admin/avaliacoes").param("tecnicoId", segundo.getId().toString()).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(1))
                .andExpect(jsonPath("content[0].nota").value(5)).andExpect(jsonPath("content[0].tecnicos.length()").value(2));
        http.perform(get("/api/admin/avaliacoes").param("tecnicoId", externo.getId().toString()).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(0));
        http.perform(get("/api/admin/suportes/desempenho").param("empresaId", b.getId().toString()).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(3))
                .andExpect(jsonPath("content[0].nome").value("Ana")).andExpect(jsonPath("content[0].avaliacoes").value(2))
                .andExpect(jsonPath("content[0].media").value(4.0)).andExpect(jsonPath("content[0].chamados").value(2))
                .andExpect(jsonPath("content[0].concluidos").value(2)).andExpect(jsonPath("content[0].noPrazo").value(2))
                .andExpect(jsonPath("content[1].media").value(5.0)).andExpect(jsonPath("content[1].avaliacoes").value(1))
                .andExpect(jsonPath("content[2].media").isEmpty()).andExpect(jsonPath("content[2].avaliacoes").value(0));
    }

    @Test void filtrosPaginacaoENotasInvalidas() throws Exception {
        var e = empresa(); var admin = usuario(PerfilUsuario.ADMIN, e); var t = usuario(PerfilUsuario.SUPORTE, e);
        for (int i = 0; i < 23; i++) chamado(e, t, 4, "Avaliação " + i);
        http.perform(get("/api/admin/avaliacoes").param("page", "1").param("nota", "4").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(23)).andExpect(jsonPath("content.length()").value(3));
        http.perform(get("/api/admin/avaliacoes").param("nota", "1").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(0));
        http.perform(get("/api/admin/avaliacoes").param("inicio", "2020-01-01").param("fim", "2020-01-02").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(0));
        for (String rota : List.of("/api/admin/avaliacoes", "/api/admin/auditoria")) {
            http.perform(get(rota).param("inicio", "2026-12-02").param("fim", "2026-01-01").header("Authorization", bearer(admin)))
                    .andExpect(status().isBadRequest());
        }
        http.perform(get("/api/admin/avaliacoes").param("nota", "6").header("Authorization", bearer(admin))).andExpect(status().isBadRequest());
    }

    @Test void avaliacoesSemFiltrosNaoGeramParametrosNulosSemTipoParaPostgres() throws Exception {
        var e = empresa(); var admin = usuario(PerfilUsuario.ADMIN, e);
        chamado(e, usuario(PerfilUsuario.SUPORTE, e), 5, "Solução validada");
        com.cobyte.api.support.CapturaSql.limpar();
        try {
            http.perform(get("/api/admin/avaliacoes").param("page", "0").header("Authorization", bearer(admin)))
                    .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(1));
            var consultas = com.cobyte.api.support.CapturaSql.consultas().stream()
                    .filter(sql -> sql.toLowerCase(java.util.Locale.ROOT).contains("join avaliacao")).toList();
            assertFalse(consultas.isEmpty(), "Deve executar a consulta real de avaliações");
            assertTrue(consultas.stream().noneMatch(sql -> java.util.regex.Pattern.compile("\\?\\s+is\\s+null", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(sql).find()),
                    "PostgreSQL não deve receber placeholders opcionais sem tipo em IS NULL");
        } finally { com.cobyte.api.support.CapturaSql.limpar(); }
    }

    @Test void filtroPorParticipanteNaoExcluiAvaliacaoSemResponsavelPrincipal() throws Exception {
        var e = empresa(); var admin = usuario(PerfilUsuario.ADMIN, e); var tecnico = usuario(PerfilUsuario.SUPORTE, e);
        var c = chamado(e, tecnico, 4, "Atendimento em equipe");
        c.setResponsavel(null); chamados.saveAndFlush(c);
        http.perform(get("/api/admin/avaliacoes").param("tecnicoId", tecnico.getId().toString()).param("nota", "4")
                .header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(1));
    }

    @Test void alteracoesDeUsuariosSlaEDiretrizesGravamAntesDepoisEAutorSemSegredos() throws Exception {
        var e = empresa(); var admin = usuario(PerfilUsuario.ADMIN, e);
        String jwt = bearer(admin);
        String body = json.writeValueAsString(Map.of("nome", "Novo suporte", "email", UUID.randomUUID()+"@teste.invalid", "senha", "SenhaSinteticaNuncaAuditar", "perfil", "SUPORTE"));
        String resposta = http.perform(post("/api/admin/usuarios").header("Authorization", jwt).contentType("application/json").content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = json.readTree(resposta).get("id").asLong();
        http.perform(patch("/api/admin/usuarios/"+id+"/acesso").header("Authorization", jwt).contentType("application/json").content("{\"ativo\":false}"))
                .andExpect(status().isOk());
        http.perform(put("/api/admin/empresa/instrucoes-ia").header("Authorization", jwt).contentType("application/json").content("{\"instrucoesIa\":\"Novas diretrizes\"}"))
                .andExpect(status().isOk());
        http.perform(put("/api/admin/empresa/politicas-sla/ALTA").header("Authorization", jwt).contentType("application/json").content("{\"minutosPrimeiraResposta\":30,\"minutosResolucao\":180}"))
                .andExpect(status().isOk());
        http.perform(delete("/api/admin/empresa/politicas-sla/ALTA").header("Authorization", jwt)).andExpect(status().isOk());
        var registros = auditoria.findAll().stream().filter(r -> r.getEmpresaId().equals(e.getId())).toList();
        assertEquals(5, registros.size());
        for (var r : registros) {
            assertEquals(admin.getId(), r.getAutorId()); assertEquals(admin.getNome(), r.getAutorNome());
            assertNotNull(r.getOcorridoEm());
            assertFalse((r.getAntes()+r.getDepois()).contains("SenhaSinteticaNuncaAuditar"));
            assertFalse((r.getAntes()+r.getDepois()).contains("senhaHash"));
        }
        var bloqueio = registros.stream().filter(r -> r.getAcao().equals("ACESSO_BLOQUEADO")).findFirst().orElseThrow();
        assertTrue(bloqueio.getAntes().contains("\"acessoLiberado\":true")); assertTrue(bloqueio.getDepois().contains("\"acessoLiberado\":false"));
        var diretrizes = registros.stream().filter(r -> r.getEntidade().equals("DIRETRIZES_IA")).findFirst().orElseThrow();
        assertTrue(diretrizes.getAntes().contains("Diretrizes anteriores")); assertTrue(diretrizes.getDepois().contains("Novas diretrizes"));
        http.perform(get("/api/admin/auditoria").param("entidade", "SLA").param("autorId", admin.getId().toString()).header("Authorization", jwt))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(2));
    }

    @Test void auditoriaSobreviveExclusaoERecusaEmpresaOuAutorExterno() throws Exception {
        var a = empresa(); var b = empresa(); var admin = usuario(PerfilUsuario.ADMIN, a); var externo = usuario(PerfilUsuario.ADMIN, b);
        var c = chamado(a, usuario(PerfilUsuario.SUPORTE, a), 5, "Bom atendimento");
        gravador.chamado(c, admin, "TESTE", "status", "ABERTO", "FECHADO");
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> gravador.registrar(a.getId(), externo,
                "TESTE", "CHAMADO", "outro", Map.of(), Map.of("status", "FECHADO")));
        gravador.registrar(b.getId(), externo, "TESTE", "USUARIO", "REGISTRO_EMPRESA_B", null, Map.of("nome", "EXTERNO"));
        http.perform(delete("/api/chamados/"+c.getIdPublico()).header("Authorization", bearer(admin))).andExpect(status().isOk());
        em.flush();
        assertFalse(chamados.existsById(c.getId()));
        http.perform(get("/api/admin/auditoria").param("empresaId", b.getId().toString()).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(2))
                .andExpect(jsonPath("content[0].acao").value("CHAMADO_EXCLUIDO"));
        http.perform(get("/api/admin/auditoria").param("autorId", externo.getId().toString()).header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(0));
    }

    @Test void statusEPrioridadeRegistramValoresEOperadorDoChamado() {
        var e = empresa(); var t = usuario(PerfilUsuario.SUPORTE, e);
        var c = chamado(e, t, null, null); c.setStatus(StatusChamado.EM_ANALISE); chamados.saveAndFlush(c);
        fluxo.alterarPrioridade(c.getId(), t.getId(), new com.cobyte.api.dto.request.AlterarPrioridadeRequest(Prioridade.ALTA));
        fluxo.alterarStatus(c.getId(), t.getId(), new com.cobyte.api.dto.request.AlterarStatusRequest(StatusChamado.EM_ATENDIMENTO, null));
        em.flush();
        var registros = auditoria.findAll().stream().filter(r -> r.getEmpresaId().equals(e.getId())).toList();
        assertTrue(registros.stream().anyMatch(r -> r.getAntes().contains("MEDIA") && r.getDepois().contains("ALTA")));
        assertTrue(registros.stream().anyMatch(r -> r.getAntes().contains("EM_ANALISE") && r.getDepois().contains("EM_ATENDIMENTO")));
        assertTrue(registros.stream().allMatch(r -> r.getAutorId().equals(t.getId())));
    }

    @Test void aprovacaoETrocaDePerfilSaoAuditadasMasTentativaEntreEmpresasNao() throws Exception {
        var a = empresa(); var b = empresa(); var admin = usuario(PerfilUsuario.ADMIN, a);
        var cliente = usuario(PerfilUsuario.CLIENTE, a); cliente.setAprovado(false); usuarios.saveAndFlush(cliente);
        var externo = usuario(PerfilUsuario.SUPORTE, b);
        http.perform(patch("/api/usuarios/"+cliente.getId()+"/aprovar").header("Authorization", bearer(admin))
                .contentType("application/json").content("{}"))
                .andExpect(status().isOk());
        http.perform(patch("/api/admin/usuarios/"+cliente.getId()).header("Authorization", bearer(admin))
                .contentType("application/json").content(json.writeValueAsString(Map.of("perfil", "SUPORTE", "empresaId", a.getId()))))
                .andExpect(status().isOk());
        http.perform(patch("/api/admin/usuarios/"+externo.getId()+"/acesso").header("Authorization", bearer(admin))
                .contentType("application/json").content("{\"ativo\":false}"))
                .andExpect(status().isForbidden());
        var registros = auditoria.findAll().stream().filter(r -> r.getEmpresaId().equals(a.getId())).toList();
        assertEquals(2, registros.size());
        assertTrue(registros.stream().anyMatch(r -> r.getAcao().equals("USUARIO_APROVADO")));
        assertTrue(registros.stream().anyMatch(r -> r.getAntes().contains("CLIENTE") && r.getDepois().contains("SUPORTE")));
    }

    @Test @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void falhaNaGravacaoDaAuditoriaReverteAlteracaoDeDiretrizes() throws Exception {
        var tx = new org.springframework.transaction.support.TransactionTemplate(transacoes);
        var admin = tx.execute(s -> usuario(PerfilUsuario.ADMIN, empresa()));
        Long empresaId = admin.getEmpresa().getId();
        try {
            org.mockito.Mockito.doThrow(new IllegalStateException("Falha sintética de auditoria"))
                    .when(auditoria).save(org.mockito.ArgumentMatchers.any(RegistroAuditoria.class));
            http.perform(put("/api/admin/empresa/instrucoes-ia").header("Authorization", bearer(admin))
                    .contentType("application/json").content("{\"instrucoesIa\":\"Não deve persistir\"}"))
                    .andExpect(status().is5xxServerError());
        } finally { org.mockito.Mockito.reset(auditoria); }
        tx.executeWithoutResult(s -> {
            assertEquals("Diretrizes anteriores", empresas.findById(empresaId).orElseThrow().getInstrucoesIa());
            assertEquals(0, auditoria.count((root, q, cb) -> cb.equal(root.get("empresaId"), empresaId)));
        });
    }


    @Test void usuariosOrdenamPerfilENomeAntesDaPaginacaoMantendoFiltrosEEmpresa() throws Exception {
        var e = empresa();
        for (int i = 0; i < 22; i++) {
            var cliente = usuario(PerfilUsuario.CLIENTE, e);
            cliente.setNome("Cliente %02d".formatted(i));
        }
        var zulu = usuario(PerfilUsuario.SUPORTE, e);
        zulu.setNome("Zulu");
        var admin = usuario(PerfilUsuario.ADMIN, e);
        admin.setNome("Z Admin");
        var ana = usuario(PerfilUsuario.SUPORTE, e);
        ana.setNome("ana");
        var externo = usuario(PerfilUsuario.ADMIN, empresa());
        externo.setNome("A Admin externo");
        usuarios.flush();
        em.clear();

        http.perform(get("/api/admin/usuarios").header("Authorization", bearer(admin))
                .param("empresaId", externo.getEmpresa().getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(25))
                .andExpect(jsonPath("totalPages").value(2))
                .andExpect(jsonPath("content[0].perfil").value("ADMIN"))
                .andExpect(jsonPath("content[1].nome").value("ana"))
                .andExpect(jsonPath("content[2].nome").value("Zulu"))
                .andExpect(jsonPath("content[3].nome").value("Cliente 00"))
                .andExpect(jsonPath("content[19].nome").value("Cliente 16"));
        http.perform(get("/api/admin/usuarios").param("page", "1").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("content.length()").value(5))
                .andExpect(jsonPath("content[0].nome").value("Cliente 17"))
                .andExpect(jsonPath("content[4].nome").value("Cliente 21"));
        http.perform(get("/api/admin/usuarios").param("perfil", "SUPORTE").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(2))
                .andExpect(jsonPath("content[0].nome").value("ana"))
                .andExpect(jsonPath("content[1].nome").value("Zulu"));
        http.perform(get("/api/admin/usuarios").param("busca", "CLIENTE 2").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("totalElements").value(2))
                .andExpect(jsonPath("content[0].nome").value("Cliente 20"))
                .andExpect(jsonPath("content[1].nome").value("Cliente 21"));
    }

    @Test void dashboardGestaoAgregaSemDuplicarEIsolaEmpresa() throws Exception {
        var e=empresa(); var admin=usuario(PerfilUsuario.ADMIN,e);
        var a=usuario(PerfilUsuario.SUPORTE,e); a.setNome("Ana"); usuarios.saveAndFlush(a);
        var b=usuario(PerfilUsuario.SUPORTE,e); b.setNome("Bruno"); usuarios.saveAndFlush(b);
        var c=chamado(e,a,5,"Ótimo"); c.adicionarTecnico(b); chamados.saveAndFlush(c);
        chamado(e,a,3,"Regular");
        chamado(e,b,null,null);
        var externa=empresa(); chamado(externa,usuario(PerfilUsuario.SUPORTE,externa),1,"Externo");
        http.perform(get("/api/admin/dashboard").header("Authorization",bearer(admin)).param("dias","0").param("empresaId",externa.getId().toString()))
            .andExpect(status().isOk()).andExpect(jsonPath("total").value(3))
            .andExpect(jsonPath("concluidos").value(2)).andExpect(jsonPath("ativos").value(1))
            .andExpect(jsonPath("media").value(4.0)).andExpect(jsonPath("avaliacoes").value(2))
            .andExpect(jsonPath("melhoresNotas[0].nome").value("Bruno"))
            .andExpect(jsonPath("melhoresNotas[0].avaliacoes").value(1))
            .andExpect(jsonPath("maisResolvidos[0].nome").value("Ana"))
            .andExpect(jsonPath("maisResolvidos[0].resolvidos").value(2))
            .andExpect(jsonPath("maisSolicitam.length()").value(3));
        for (var perfil:List.of(PerfilUsuario.CLIENTE,PerfilUsuario.SUPORTE,PerfilUsuario.SUPER_ADMIN)) {
            var u=usuario(perfil,perfil==PerfilUsuario.SUPER_ADMIN?null:e);
            http.perform(get("/api/admin/dashboard").header("Authorization",bearer(u))).andExpect(status().isForbidden());
        }
        http.perform(get("/api/admin/dashboard").header("Authorization",bearer(admin)).param("dias","-1")).andExpect(status().isBadRequest());
    }

    @Test void listagemPaginaAntesDeMapearPreservaEscopoESeparaHistorico() throws Exception {
        var e=empresa(); var tecnico=usuario(PerfilUsuario.SUPORTE,e);
        for(int i=0;i<23;i++) { var c=chamado(e,tecnico,null,null); c.setTitulo("Teste "+i); chamados.saveAndFlush(c); }
        chamado(e,tecnico,5,"Encerrado");
        var outra=empresa(); chamado(outra,usuario(PerfilUsuario.SUPORTE,outra),null,null);
        em.clear();
        http.perform(get("/api/chamados/listagem").header("Authorization",bearer(tecnico)).param("visao","ativos").param("size","20"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.totalElements").value(23))
            .andExpect(jsonPath("pagina.content.length()").value(20)).andExpect(jsonPath("status.ABERTO").value(23))
            .andExpect(jsonPath("pagina.content[0].descricao").doesNotExist())
            .andExpect(jsonPath("pagina.content[0].tecnicos.length()").value(1));
        http.perform(get("/api/chamados/listagem").header("Authorization",bearer(tecnico)).param("visao","ativos").param("page","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.content.length()").value(3));
        http.perform(get("/api/chamados/listagem").header("Authorization",bearer(tecnico)).param("visao","historico"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.totalElements").value(1))
            .andExpect(jsonPath("pagina.content[0].slaStatus").value("CUMPRIDO"));
        http.perform(get("/api/chamados/listagem").header("Authorization",bearer(tecnico)).param("visao","ativos").param("busca","Teste 22"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.totalElements").value(1));
        http.perform(get("/api/chamados/listagem").header("Authorization",bearer(tecnico)).param("size","101"))
            .andExpect(status().isBadRequest());
    }

    @Test void filtrosSlaEMensagemNaoVazamNotasInternasNemMensagensProprias() throws Exception {
        var e=empresa(); var tecnico=usuario(PerfilUsuario.SUPORTE,e);
        var c=chamado(e,tecnico,null,null); var cliente=c.getSolicitante();
        c.setPrazoResolucao(LocalDateTime.now().plusMinutes(20)); chamados.saveAndFlush(c);
        var mensagem=Mensagem.builder().chamado(c).usuario(tecnico).conteudo("Nota interna").visivelApenasSuporte(true).build();
        em.persist(mensagem); em.flush();
        http.perform(get("/api/chamados/listagem").header("Authorization",bearer(cliente)).param("mensagem","sim"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.totalElements").value(0));
        mensagem.setVisivelApenasSuporte(false); em.flush();
        http.perform(get("/api/chamados/listagem").header("Authorization",bearer(cliente)).param("mensagem","sim").param("sla","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.totalElements").value(1))
            .andExpect(jsonPath("pagina.content[0].temNovaMensagem").value(true));
        http.perform(get("/api/chamados/listagem").header("Authorization",bearer(tecnico)).param("mensagem","sim"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.totalElements").value(0));
        c.setStatus(StatusChamado.FECHADO); em.flush();
        http.perform(get("/api/chamados/listagem").header("Authorization",bearer(cliente)).param("visao","historico").param("mensagem","sim"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.totalElements").value(0));
    }

    @Test void visaoMeusERevisaoCompartilhadaNaoIncluemOutraEmpresa() throws Exception {
        var e=empresa(); var tecnico=usuario(PerfilUsuario.SUPORTE,e);
        var c=chamado(e,tecnico,null,null); var cliente=c.getSolicitante();
        var outro=usuario(PerfilUsuario.CLIENTE,e);
        http.perform(get("/api/chamados/listagem").header("Authorization",bearer(outro)).param("visao","meus"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.totalElements").value(0));
        http.perform(get("/api/chamados/listagem").header("Authorization",bearer(outro)).param("visao","ativos"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.totalElements").value(1));
        String antes=http.perform(get("/api/chamados/revisao").header("Authorization",bearer(cliente))).andReturn().getResponse().getContentAsString();
        var externa=empresa();
        gravador.registrar(externa.getId(),usuario(PerfilUsuario.ADMIN,externa),"TESTE","CHAMADO","Externo",null,Map.of("teste",true)); em.flush();
        assertEquals(antes,http.perform(get("/api/chamados/revisao").header("Authorization",bearer(cliente))).andReturn().getResponse().getContentAsString());
        gravador.registrar(e.getId(),tecnico,"TESTE","CHAMADO",c.getProtocolo(),null,Map.of("teste",true)); em.flush();
        assertNotEquals(antes,http.perform(get("/api/chamados/revisao").header("Authorization",bearer(cliente))).andReturn().getResponse().getContentAsString());
    }

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate consultasJdbc;

    @Test void quantidadeDeConsultasNaoCresceComOTamanhoDaPagina() throws Exception {
        var e=empresa(); var tecnico=usuario(PerfilUsuario.SUPORTE,e);
        for(int i=0;i<25;i++) chamado(e,tecnico,null,null);
        var token=bearer(tecnico);
        em.clear();
        org.mockito.Mockito.clearInvocations(consultasJdbc);
        com.cobyte.api.support.CapturaSql.limpar();
        http.perform(get("/api/chamados/listagem").header("Authorization",token).param("size","1"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.content.length()").value(1));
        long pequenas=org.mockito.Mockito.mockingDetails(consultasJdbc).getInvocations().stream()
            .filter(i->Set.of("query","queryForObject").contains(i.getMethod().getName())).count();
        long jpaPequenas=com.cobyte.api.support.CapturaSql.consultas().size();
        em.clear();
        org.mockito.Mockito.clearInvocations(consultasJdbc);
        com.cobyte.api.support.CapturaSql.limpar();
        http.perform(get("/api/chamados/listagem").header("Authorization",token).param("size","25"))
            .andExpect(status().isOk()).andExpect(jsonPath("pagina.content.length()").value(25));
        long grandes=org.mockito.Mockito.mockingDetails(consultasJdbc).getInvocations().stream()
            .filter(i->Set.of("query","queryForObject").contains(i.getMethod().getName())).count();
        assertTrue(pequenas>0);
        assertEquals(pequenas,grandes,"Leituras JDBC não podem crescer por chamado");
        assertEquals(jpaPequenas,com.cobyte.api.support.CapturaSql.consultas().size(),"Nenhuma coleção lazy por linha");
        com.cobyte.api.support.CapturaSql.limpar();
    }

    private Chamado chamado(Empresa empresa, Usuario tecnico, Integer nota, String comentario) {
        var cliente = usuario(PerfilUsuario.CLIENTE, empresa);
        var agora = LocalDateTime.now();
        var c = Chamado.builder().empresa(empresa).solicitante(cliente).responsavel(tecnico)
                .protocolo("COB-"+UUID.randomUUID().toString().substring(0, 12)).titulo("Chamado de teste").descricao("Relato de teste")
                .status(nota == null ? StatusChamado.ABERTO : StatusChamado.FECHADO).categoria(CategoriaChamado.ERRO_FUNCIONAL)
                .prioridade(Prioridade.MEDIA).abertoEm(agora.minusHours(2)).resolvidoEm(nota == null ? null : agora)
                .prazoResolucao(agora.plusHours(2)).prazoPrimeiraResposta(agora.minusHours(1))
                .avaliacao(nota == null ? null : Avaliacao.builder().notaAvaliacao(nota).comentarioAvaliacao(comentario).avaliadoEm(agora).build()).build();
        c.adicionarTecnico(tecnico);
        return chamados.saveAndFlush(c);
    }
    private Empresa empresa() {
        return empresas.saveAndFlush(Empresa.builder().nome("Empresa teste").cnpj(UUID.randomUUID().toString().substring(0,18))
                .instrucoesIa("Diretrizes anteriores").build());
    }
    private Usuario usuario(PerfilUsuario perfil, Empresa empresa) {
        return usuarios.saveAndFlush(Usuario.builder().nome("Usuário teste").email(UUID.randomUUID()+"@teste.invalid")
                .senhaHash("sintetica").aprovado(true).perfil(perfil).empresa(empresa).build());
    }
    private String bearer(Usuario u) { return "Bearer " + tokens.gerar(u).valor(); }
}
