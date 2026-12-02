package com.cobyte.api.service;

import com.cobyte.api.repository.ChamadoRepository;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Properties;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailServiceTest {
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void enviaLinkClicavelETextoAlternativo(boolean comChamado) throws Exception {
        var sender = mock(JavaMailSender.class);
        var chamados = mock(ChamadoRepository.class);
        var service = new EmailService(sender, chamados);
        ReflectionTestUtils.setField(service, "remetente", "suporte@cobyte.test");
        ReflectionTestUtils.setField(service, "frontendUrl", "https://cobyte.test/");
        var id = comChamado ? UUID.randomUUID() : null;
        if (comChamado) when(chamados.destinatarioEmailPermitido(id, "cliente@cobyte.test")).thenReturn(true);
        var mensagem = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(mensagem);

        service.enviar(new EmailService.EmailNotificacao("cliente@cobyte.test", "Status atualizado",
                "<script>conteudo</script>", "Cliente", id, comChamado ? "COB-123" : null,
                "Titulo", "Aberto", "STATUS"));

        verify(sender).send(mensagem);
        mensagem.saveChanges();
        var url = "https://cobyte.test/" + (comChamado ? "chamados/" + id : "login");
        var html = conteudo(mensagem, "text/html");
        assertTrue(html.contains("href='" + url + "'"));
        assertTrue(html.contains(comChamado ? "Ver chamado" : "Acessar Cobyte"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertFalse(html.contains("<script>"));
        if (comChamado) assertTrue(conteudo(mensagem, "text/plain").contains(url));
        assertFalse(html.contains("/chamados/null"));
    }

    private String conteudo(Part parte, String tipo) throws Exception {
        if (parte.isMimeType(tipo)) return (String) parte.getContent();
        if (parte.getContent() instanceof Multipart partes) {
            for (int i = 0; i < partes.getCount(); i++) {
                var resultado = conteudo(partes.getBodyPart(i), tipo);
                if (!resultado.isEmpty()) return resultado;
            }
        }
        return "";
    }
}
