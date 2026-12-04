package com.cobyte.api.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

@Component @Slf4j
@ConditionalOnProperty(name="cobyte.ia.fila-habilitada",havingValue="true",matchIfMissing=true)
public class TriagemPendenteJob {
    private final ChamadoService chamados;
    private final Executor executor;
    private final AtomicBoolean ocupado = new AtomicBoolean();
    public TriagemPendenteJob(ChamadoService chamados,@Qualifier("triagemExecutor") Executor executor) {
        this.chamados=chamados; this.executor=executor;
    }
    @Scheduled(fixedDelayString="${cobyte.ia.fila-intervalo-ms:3000}",initialDelayString="${cobyte.ia.fila-intervalo-ms:3000}")
    public void verificar() {
        if (!ocupado.compareAndSet(false,true)) return;
        try {
            executor.execute(() -> {
                try { chamados.processarProximaTriagem(); }
                catch (RuntimeException erro) { log.error("Falha no worker de triagem: tipo={}",erro.getClass().getSimpleName()); }
                finally { ocupado.set(false); }
            });
        } catch (RuntimeException erro) {
            ocupado.set(false);
            log.warn("Worker de triagem ocupado: tipo={}",erro.getClass().getSimpleName());
        }
    }
}
