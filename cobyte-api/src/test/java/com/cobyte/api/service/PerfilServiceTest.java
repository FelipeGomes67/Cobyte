package com.cobyte.api.service;

import com.cobyte.api.dto.request.AtualizarPerfilRequest;
import com.cobyte.api.model.entity.*;
import com.cobyte.api.model.enums.PerfilUsuario;
import com.cobyte.api.repository.*;
import jakarta.validation.Validation;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.*;
import org.springframework.web.server.ResponseStatusException;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.Optional;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PerfilServiceTest {
    @TempDir Path fotos;
    UsuarioRepository usuarios;
    EmpresaRepository empresas;
    PerfilService service;
    Usuario usuario;

    @BeforeEach void preparar() {
        usuarios = mock(UsuarioRepository.class);
        empresas = mock(EmpresaRepository.class);
        service = new PerfilService(usuarios, mock(PasswordEncoder.class), empresas, fotos.toString(), null, mock(AuditoriaService.class));
        usuario = Usuario.builder().id(1L).nome("Cliente").email("cliente@teste.com")
                .perfil(PerfilUsuario.CLIENTE).build();
        when(usuarios.findById(1L)).thenReturn(Optional.of(usuario));
        when(usuarios.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test void empresaDigitadaNaoAlteraVinculoCadastral() {
        var empresa = Empresa.builder().id(10L).nome("Empresa cadastrada").build();
        usuario.setEmpresa(empresa);
        var erro = assertThrows(ResponseStatusException.class, () -> service.atualizar(1L,
                new AtualizarPerfilRequest("Cliente", "cliente@teste.com", null, " Nova empresa ")));
        assertEquals(403, erro.getStatusCode().value());
        assertSame(empresa, usuario.getEmpresa());
        verifyNoInteractions(empresas);
        verify(usuarios, never()).saveAndFlush(any());
    }

    @Test void editarNomePreservaEmpresaVinculada() {
        var empresa = Empresa.builder().id(10L).nome("Empresa cadastrada").build();
        usuario.setEmpresa(empresa);
        var resposta = service.atualizar(1L,
                new AtualizarPerfilRequest("Novo nome", "cliente@teste.com", null, null));
        assertEquals("Novo nome", usuario.getNome());
        assertEquals(10L, resposta.empresaId());
        assertSame(empresa, usuario.getEmpresa());
        verify(usuarios).saveAndFlush(usuario);
        verifyNoInteractions(empresas);
    }

    @Test void empresaLivreSemCadastroNaoCriaVinculo() {
        var erro = assertThrows(ResponseStatusException.class, () -> service.atualizar(1L,
                new AtualizarPerfilRequest("Cliente", "cliente@teste.com", null, "Empresa livre")));
        assertEquals(403, erro.getStatusCode().value());
        assertNull(usuario.getEmpresa());
        verify(usuarios, never()).saveAndFlush(any());
        verifyNoInteractions(empresas);
    }

    @Test void clienteNaoPodeVincularEmpresaMesmoAtiva() {
        usuario.setEmpresaInformada("Nome antigo");
        var empresa = Empresa.builder().id(20L).nome("Empresa escolhida").ativa(true).build();
        when(empresas.findById(20L)).thenReturn(Optional.of(empresa));
        var erro = assertThrows(ResponseStatusException.class, () -> service.atualizar(1L,
                new AtualizarPerfilRequest("Cliente", "cliente@teste.com", null, null, null, null, 20L)));
        assertEquals(403, erro.getStatusCode().value());
        assertNull(usuario.getEmpresa());
        assertEquals("Nome antigo", usuario.getEmpresaInformada());
        verifyNoInteractions(empresas);
        verify(usuarios, never()).saveAndFlush(any());
    }

    @Test void selecaoDeEmpresaInativaPreservaVinculoAtual() {
        var atual = Empresa.builder().id(10L).nome("Atual").build();
        usuario.setEmpresa(atual);
        when(empresas.findById(20L)).thenReturn(Optional.of(Empresa.builder().id(20L).ativa(false).build()));
        var erro = assertThrows(ResponseStatusException.class, () -> service.atualizar(1L,
                new AtualizarPerfilRequest("Cliente", "cliente@teste.com", null, null, null, null, 20L)));
        assertEquals(403, erro.getStatusCode().value());
        assertSame(atual, usuario.getEmpresa());
    }

    @Test void suporteNaoPodeAlterarPropriaEmpresaPorId() {
        usuario.setPerfil(PerfilUsuario.SUPORTE);
        var erro = assertThrows(ResponseStatusException.class, () -> service.atualizar(1L,
                new AtualizarPerfilRequest("Cliente", "cliente@teste.com", null, null, null, null, 20L)));
        assertEquals(403, erro.getStatusCode().value());
        verifyNoInteractions(empresas);
    }

    @Test void atualizarPerfilNaoPermiteSobrescreverFotoViaJson() {
        usuario.setFotoPerfil("/api/usuarios/1/foto?v=original");
        var request = new AtualizarPerfilRequest("Cliente", "cliente@teste.com", null, null,
                null, "https://exemplo.com/avatar.png");
        var erro = assertThrows(ResponseStatusException.class, () -> service.atualizar(1L, request));
        assertEquals(400, erro.getStatusCode().value());
        assertEquals("/api/usuarios/1/foto?v=original", usuario.getFotoPerfil());
        verify(usuarios, never()).saveAndFlush(any());
    }

    @Test void validarJsonRejeitaCampoDeFoto() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var request = new AtualizarPerfilRequest("Cliente", "cliente@teste.com", null, null, null, "");
            assertTrue(factory.getValidator().validate(request).stream()
                    .anyMatch(v -> v.getPropertyPath().toString().equals("fotoPerfil")));
        }
    }
}
