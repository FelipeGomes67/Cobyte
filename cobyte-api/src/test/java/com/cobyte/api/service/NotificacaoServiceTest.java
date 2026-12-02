package com.cobyte.api.service;

import com.cobyte.api.dto.request.ConfiguracaoNotificacaoRequest;
import com.cobyte.api.model.entity.Usuario;
import com.cobyte.api.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.context.ApplicationEventPublisher;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificacaoServiceTest {
    NotificacaoRepository notificacoes;
    UsuarioRepository usuarios;
    ApplicationEventPublisher eventos;
    NotificacaoService service;
    Usuario usuario;

    @BeforeEach void preparar() {
        notificacoes = mock(NotificacaoRepository.class);
        usuarios = mock(UsuarioRepository.class);
        eventos = mock(ApplicationEventPublisher.class);
        service = new NotificacaoService(notificacoes, usuarios, eventos);
        usuario = Usuario.builder().id(1L).email("cliente@teste.com").build();
        when(usuarios.findById(1L)).thenReturn(Optional.of(usuario));
    }

    @Test void enviaEmailMesmoComPreferenciaLegadaDesativada() {
        usuario.setPreferenciasNotificacao(Map.of("notificarEmail", false));
        service.emitir(usuario, 2L, null, "MENSAGEM", "Titulo", "Texto");
        verify(notificacoes).save(any());
        verify(eventos).publishEvent(new EmailService.EmailNotificacao("cliente@teste.com", "Titulo", "Texto"));
    }

    @Test void filtrosBloqueiamEmailENotificacaoDoTipoSelecionado() {
        for (String[] caso : List.of(new String[]{"MENSAGEM", "novasMensagens"},
                new String[]{"ATRIBUICAO", "atribuicoes"}, new String[]{"STATUS", "alteracoesStatus"})) {
            usuario.setPreferenciasNotificacao(Map.of(caso[1], false));
            service.emitir(usuario, 2L, null, caso[0], "Titulo", "Texto");
        }
        verifyNoInteractions(notificacoes, eventos);
    }

    @Test void filtrosSaoIndependentes() {
        usuario.setPreferenciasNotificacao(Map.of("novasMensagens", false));
        service.emitir(usuario, 2L, null, "ATRIBUICAO", "Titulo", "Texto");
        verify(eventos).publishEvent(any(EmailService.EmailNotificacao.class));
    }

    @Test void naoNotificaOProprioAutor() {
        service.emitir(usuario, 1L, null, "MENSAGEM", "Titulo", "Texto");
        verifyNoInteractions(notificacoes, eventos);
    }

    @Test void alertaCriticoNaoGeraRegistroEmailOuPushParaOutrosPerfisOuSuportePendente() {
        for (var perfil : com.cobyte.api.model.enums.PerfilUsuario.values()) {
            usuario.setPerfil(perfil);
            usuario.setAprovado(perfil != com.cobyte.api.model.enums.PerfilUsuario.SUPORTE);
            service.emitir(usuario, null, null, "CHAMADO_CRITICO", "Crítico", "Alerta");
        }
        verifyNoInteractions(notificacoes, eventos);
    }

    @Test void alertaCriticoPermiteSuporteAprovadoMasMantemIsolamentoDaEmpresa() {
        var empresa = com.cobyte.api.model.entity.Empresa.builder().id(10L).build();
        var outra = com.cobyte.api.model.entity.Empresa.builder().id(20L).build();
        usuario.setPerfil(com.cobyte.api.model.enums.PerfilUsuario.SUPORTE);
        usuario.setAprovado(true); usuario.setEmpresa(empresa);
        var chamado = com.cobyte.api.model.entity.Chamado.builder().empresa(outra).build();
        service.emitir(usuario, null, chamado, "CHAMADO_CRITICO", "Crítico", "Alerta");
        verifyNoInteractions(notificacoes, eventos);
        chamado.setEmpresa(empresa);
        service.emitir(usuario, null, chamado, "CHAMADO_CRITICO", "Crítico", "Alerta");
        verify(notificacoes).save(any());
        verify(eventos).publishEvent(any(WebPushService.Evento.class));
        verify(eventos).publishEvent(any(EmailService.EmailNotificacao.class));
    }

    @Test void preferenciasAusentesHabilitamTodosOsTipos() {
        usuario.setPreferenciasNotificacao(null);
        assertEquals(new ConfiguracaoNotificacaoRequest(true, true, true), service.preferencias(1L));
        service.emitir(usuario, 2L, null, "MENSAGEM", "Titulo", "Texto");
        verify(eventos).publishEvent(any(EmailService.EmailNotificacao.class));
    }

    @Test void atualizaFiltrosERemovePreferenciaLegada() {
        usuario.setPreferenciasNotificacao(Map.of("notificarEmail", false));
        var esperado = new ConfiguracaoNotificacaoRequest(false, true, false);
        assertEquals(esperado, service.preferencias(1L, esperado));
        assertEquals(esperado, service.preferencias(1L));
        assertFalse(usuario.getPreferenciasNotificacao().containsKey("notificarEmail"));
    }
}
