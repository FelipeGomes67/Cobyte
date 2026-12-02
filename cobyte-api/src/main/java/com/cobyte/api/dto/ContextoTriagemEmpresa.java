package com.cobyte.api.dto;

import com.cobyte.api.model.entity.Empresa;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Snapshot imutável carregado do chamado, nunca de um empresaId enviado pelo cliente. */
public record ContextoTriagemEmpresa(Long empresaId, String empresaNome, String instrucoesIa) {
    public ContextoTriagemEmpresa {
        if (empresaId == null || empresaId <= 0)
            throw new IllegalArgumentException("Empresa obrigatória para triagem contextual");
        empresaNome = limitar(empresaNome, 255);
        instrucoesIa = limitar(instrucoesIa, 6000);
    }

    public static ContextoTriagemEmpresa from(Empresa empresa) {
        return new ContextoTriagemEmpresa(empresa.getId(), empresa.getNome(), empresa.getInstrucoesIa());
    }

    /** Hash do snapshot completo; mudanças de nome, empresa ou instruções geram nova versão. */
    public String versao() {
        String entrada = empresaId + ":" + empresaNome.length() + ":" + empresaNome
                + ":" + instrucoesIa.length() + ":" + instrucoesIa;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(entrada.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }

    /** Snapshot textual limitado aos mesmos campos utilizados na inferência, sem CNPJ ou dados de usuários. */
    public String resumo() {
        return "Empresa " + empresaId + ": " + empresaNome + "\nInstruções: "
                + (instrucoesIa.isEmpty() ? "Não configuradas; critérios gerais de suporte." : instrucoesIa);
    }

    private static String limitar(String valor, int limite) {
        String texto = valor == null ? "" : valor.strip();
        return texto.substring(0, Math.min(texto.length(), limite));
    }
}
