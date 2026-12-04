package com.cobyte.api;

import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class FusoHorarioTest {
    @Test void servidorUtcUsaBrasiliaNasDatasOperacionaisSemAlterarInstantes() throws Exception {
        // JVM separada simula o container UTC sem modificar o fuso dos outros testes.
        var executavelJava = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var processo = new ProcessBuilder(executavelJava, "-Duser.timezone=UTC", "-cp",
                System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")),
                Verificar.class.getName()).redirectErrorStream(true).start();
        try {
            assertTrue(processo.waitFor(20, TimeUnit.SECONDS), "Verificação do fuso excedeu o prazo");
            assertEquals(0, processo.exitValue(), new String(processo.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        } finally {
            processo.destroyForcibly();
        }
    }

    public static class Verificar {
        public static void main(String[] args) {
            assertEquals(ZoneId.of("UTC"), ZoneId.systemDefault());
            var instante = Instant.parse("2026-12-04T11:00:00Z");
            CobyteApiApplication.configurarFusoHorario();
            assertEquals(ZoneId.of("America/Sao_Paulo"), ZoneId.systemDefault());
            assertEquals(LocalDateTime.of(2026, 12, 4, 8, 0), LocalDateTime.ofInstant(instante, ZoneId.systemDefault()));
            var antes = Instant.now();
            var local = LocalDateTime.now();
            var depois = Instant.now();
            var convertido = local.atZone(ZoneId.of("America/Sao_Paulo")).toInstant();
            assertFalse(convertido.isBefore(antes));
            assertFalse(convertido.isAfter(depois));
            assertEquals(instante, LocalDateTime.ofInstant(instante, ZoneId.systemDefault()).atZone(ZoneId.systemDefault()).toInstant());
        }
    }
}
