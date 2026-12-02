package com.cobyte.api.dto.response;

public record EmpresaContratanteResponse(Long id, String nome, String cnpj, boolean ativa,
        boolean administradorDefinido) {}
