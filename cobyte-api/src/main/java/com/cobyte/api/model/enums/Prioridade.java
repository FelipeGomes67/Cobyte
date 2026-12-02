package com.cobyte.api.model.enums;

public enum Prioridade {
    CRITICA, ALTA, MEDIA, BAIXA, MELHORIA;

    public String descricaoFormatada() {
        return switch (this) {
            case CRITICA -> "Crítica";
            case ALTA -> "Alta";
            case MEDIA -> "Média";
            case BAIXA -> "Baixa";
            case MELHORIA -> "Melhoria";
        };
    }
}
