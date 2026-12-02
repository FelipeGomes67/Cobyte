package com.cobyte.api;

import com.cobyte.api.model.entity.Empresa;
import com.cobyte.api.model.entity.Usuario;
import com.cobyte.api.model.enums.PerfilUsuario;
import com.cobyte.api.repository.EmpresaRepository;
import com.cobyte.api.repository.UsuarioRepository;
import com.cobyte.api.service.TokenService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "cobyte.jwt.secret=chave-sintetica-exclusiva-testes-assistente",
    "spring.datasource.url=jdbc:h2:mem:assistente-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc @Transactional
class AssistenteEmpresaTest {
    private static final String ROTA = "/api/admin/empresa/assistente";
    @Autowired MockMvc http;
    @Autowired EmpresaRepository empresas;
    @Autowired UsuarioRepository usuarios;
    @Autowired TokenService tokens;
    @Autowired ObjectMapper json;
    @Autowired EntityManager em;
    @MockitoBean com.cobyte.api.service.ClassificadorIaService classificador;
    @MockitoBean com.cobyte.api.service.TranscricaoService transcricao;

    @Test void empresaLegadaRetornaFormularioVazio() throws Exception {
        var admin = usuario(PerfilUsuario.ADMIN, empresa());
        http.perform(get(ROTA).header("Authorization", bearer(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("ramo").value("")).andExpect(jsonPath("ramoOutro").value(""))
                .andExpect(jsonPath("sistemasCriticos").value("")).andExpect(jsonPath("informacoesAdicionais").value(""));
    }

    @Test void salvaRecarregaEEditaSemModificarDiretrizesAplicadas() throws Exception {
        var empresa = empresa();
        Long id = empresa.getId();
        var admin = usuario(PerfilUsuario.ADMIN, empresa);
        String jwt = bearer(admin);
        var dados = dados();
        dados.put("ramo", "Outro"); dados.put("ramoOutro", "Operação portuária");
        dados.put("sistemasCriticos", "Guindastes e controle de acesso");
        dados.put("informacoesAdicionais", "Turnos\nOperação 24 horas");
        http.perform(put(ROTA).header("Authorization", jwt).contentType("application/json").content(json.writeValueAsString(dados)))
                .andExpect(status().isOk());
        em.flush(); em.clear();
        http.perform(get(ROTA).header("Authorization", jwt)).andExpect(status().isOk())
                .andExpect(jsonPath("ramoOutro").value("Operação portuária"))
                .andExpect(jsonPath("informacoesAdicionais").value("Turnos\nOperação 24 horas"));
        assertEquals("Diretrizes já aplicadas", empresas.findById(id).orElseThrow().getInstrucoesIa());
        dados.put("sistemasCriticos", "Guindastes, acesso e movimentação de cargas");
        http.perform(put(ROTA).header("Authorization", jwt).contentType("application/json").content(json.writeValueAsString(dados)))
                .andExpect(status().isOk());
        em.flush(); em.clear();
        assertEquals("Guindastes, acesso e movimentação de cargas", empresas.findById(id).orElseThrow().getAssistente().getSistemasCriticos());
    }

    @Test void idExternoNaoAlteraEmpresaDeDestino() throws Exception {
        var a = empresa(); var b = empresa();
        var adminA = usuario(PerfilUsuario.ADMIN, a); var adminB = usuario(PerfilUsuario.ADMIN, b);
        var entrada = new HashMap<String, Object>(dados()); entrada.put("ramo", "Empresa A"); entrada.put("empresaId", b.getId());
        http.perform(put(ROTA).param("empresaId", b.getId().toString()).header("Authorization", bearer(adminA))
                .contentType("application/json").content(json.writeValueAsString(entrada))).andExpect(status().isOk());
        http.perform(get(ROTA).header("Authorization", bearer(adminB))).andExpect(status().isOk()).andExpect(jsonPath("ramo").value(""));
        http.perform(get(ROTA).param("empresaId", b.getId().toString()).header("Authorization", bearer(adminA)))
                .andExpect(status().isOk()).andExpect(jsonPath("ramo").value("Empresa A"));
    }

    @Test void somenteAdminAprovadoDaEmpresaPodeLerEGravar() throws Exception {
        http.perform(get(ROTA)).andExpect(status().isUnauthorized());
        http.perform(put(ROTA).contentType("application/json").content(json.writeValueAsString(dados()))).andExpect(status().isUnauthorized());
        var empresa = empresa();
        for (var perfil : new PerfilUsuario[]{PerfilUsuario.CLIENTE, PerfilUsuario.SUPORTE, PerfilUsuario.SUPER_ADMIN}) {
            var u = usuario(perfil, perfil == PerfilUsuario.SUPER_ADMIN ? null : empresa);
            http.perform(get(ROTA).header("Authorization", bearer(u))).andExpect(status().isForbidden());
            http.perform(put(ROTA).header("Authorization", bearer(u)).contentType("application/json")
                    .content(json.writeValueAsString(dados()))).andExpect(status().isForbidden());
        }
        var pendente = usuario(PerfilUsuario.ADMIN, empresa); pendente.setAprovado(false); usuarios.saveAndFlush(pendente);
        http.perform(get(ROTA).header("Authorization", bearer(pendente))).andExpect(status().isForbidden());
    }

    @Test void aceitaRascunhoParcialMasRecusaCamposAusentesOuAcimaDosLimites() throws Exception {
        var admin = usuario(PerfilUsuario.ADMIN, empresa());
        http.perform(put(ROTA).header("Authorization", bearer(admin)).contentType("application/json")
                .content(json.writeValueAsString(dados()))).andExpect(status().isOk());
        for (var limite : Map.of("ramo", 120, "ramoOutro", 120, "regimeOperacao", 160,
                "sistemasCriticos", 600, "sistemasInternos", 500, "informacoesAdicionais", 1800).entrySet()) {
            var entrada = dados(); entrada.put(limite.getKey(), "a".repeat(limite.getValue() + 1));
            http.perform(put(ROTA).header("Authorization", bearer(admin)).contentType("application/json")
                    .content(json.writeValueAsString(entrada))).andExpect(status().isBadRequest());
        }
        http.perform(put(ROTA).header("Authorization", bearer(admin)).contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        var empresa = empresas.findById(admin.getEmpresa().getId()).orElseThrow();
        empresa.setAtiva(false); empresas.saveAndFlush(empresa);
        http.perform(put(ROTA).header("Authorization", bearer(admin)).contentType("application/json")
                .content(json.writeValueAsString(dados()))).andExpect(status().isConflict());
    }

    private Map<String, String> dados() {
        var dados = new LinkedHashMap<String, String>();
        for (String campo : List.of("ramo", "ramoOutro", "regimeOperacao", "sistemasCriticos", "sistemasInternos", "informacoesAdicionais")) dados.put(campo, "");
        return dados;
    }
    private Empresa empresa() {
        return empresas.saveAndFlush(Empresa.builder().nome("Empresa de teste").cnpj(UUID.randomUUID().toString().substring(0, 18))
                .instrucoesIa("Diretrizes já aplicadas").build());
    }
    private Usuario usuario(PerfilUsuario perfil, Empresa empresa) {
        return usuarios.saveAndFlush(Usuario.builder().nome("Teste").email(UUID.randomUUID()+"@teste.invalid")
                .senhaHash("sintetica").aprovado(true).perfil(perfil).empresa(empresa).build());
    }
    private String bearer(Usuario usuario) { return "Bearer " + tokens.gerar(usuario).valor(); }
}
