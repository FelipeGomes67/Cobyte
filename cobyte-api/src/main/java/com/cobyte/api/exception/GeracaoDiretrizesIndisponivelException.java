package com.cobyte.api.exception;

public class GeracaoDiretrizesIndisponivelException extends RuntimeException {
    public GeracaoDiretrizesIndisponivelException() {
        super("O serviço de IA não respondeu no momento. Tente gerar as diretrizes novamente em instantes.");
    }
}
