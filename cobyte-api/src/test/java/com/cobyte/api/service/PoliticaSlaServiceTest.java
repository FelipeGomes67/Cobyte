package com.cobyte.api.service;

import com.cobyte.api.model.entity.*;
import com.cobyte.api.model.enums.Prioridade;
import com.cobyte.api.repository.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PoliticaSlaServiceTest {
    private final EmpresaPoliticaSlaRepository empresas = mock(EmpresaPoliticaSlaRepository.class);
    private final PoliticaSlaRepository padroes = mock(PoliticaSlaRepository.class);
    private final PoliticaSlaService service = new PoliticaSlaService(empresas, padroes);

    @Test void politicaDaEmpresaPrevaleceSemVazarParaOutraEmpresa() {
        when(empresas.findByEmpresaIdAndPrioridade(1L, Prioridade.ALTA)).thenReturn(Optional.of(
                EmpresaPoliticaSla.builder().minutosPrimeiraResposta(15).minutosResolucao(90).build()));
        when(padroes.findByPrioridade(Prioridade.ALTA)).thenReturn(Optional.of(
                PoliticaSla.builder().minutosPrimeiraResposta(45).minutosResolucao(300).build()));
        assertEquals(new PoliticaSlaService.Prazos(15,90,true), service.resolver(1L,Prioridade.ALTA));
        assertEquals(new PoliticaSlaService.Prazos(45,300,false), service.resolver(2L,Prioridade.ALTA));
    }

    @Test void ausenciaDePoliticasUtilizaValoresDeSeguranca() {
        assertEquals(new PoliticaSlaService.Prazos(120,120,false), service.resolver(1L,Prioridade.CRITICA));
        assertEquals(new PoliticaSlaService.Prazos(120,240,false), service.resolver(1L,Prioridade.ALTA));
        assertEquals(new PoliticaSlaService.Prazos(120,720,false), service.resolver(1L,Prioridade.MEDIA));
        assertEquals(new PoliticaSlaService.Prazos(120,2880,false), service.resolver(1L,Prioridade.BAIXA));
    }

    @Test void recalculoAcrescentaPausasSemReiniciarContagemNaHoraAtual() {
        var inicio = LocalDateTime.of(2026,1,1,10,0);
        var c = Chamado.builder().empresa(Empresa.builder().id(1L).build()).abertoEm(inicio).prioridade(Prioridade.ALTA).build();
        c.getPausasSla().add(PausaSla.builder().inicio(inicio.plusMinutes(10)).fim(inicio.plusMinutes(40)).build());
        when(empresas.findByEmpresaIdAndPrioridade(1L,Prioridade.ALTA)).thenReturn(Optional.of(
                EmpresaPoliticaSla.builder().minutosPrimeiraResposta(20).minutosResolucao(90).build()));
        service.recalcularPrazos(c);
        assertEquals(inicio.plusMinutes(120),c.getPrazoResolucao());
        assertEquals(inicio.plusMinutes(50),c.getPrazoPrimeiraResposta());
        c.setPrimeiraRespostaEm(inicio.plusMinutes(45));
        c.setPrazoPrimeiraResposta(inicio.plusMinutes(46));
        service.recalcularPrazos(c);
        assertEquals(inicio.plusMinutes(46),c.getPrazoPrimeiraResposta());
    }

    @Test void melhoriaEPrioridadeIndefinidaContinuamSemSla() {
        var c = Chamado.builder().empresa(Empresa.builder().id(1L).build()).abertoEm(LocalDateTime.now()).build();
        for (Prioridade p : new Prioridade[]{null, Prioridade.MELHORIA}) {
            c.setPrioridade(p); c.setPrazoResolucao(LocalDateTime.now()); c.setPrazoPrimeiraResposta(LocalDateTime.now());
            service.recalcularPrazos(c);
            assertNull(c.getPrazoResolucao()); assertNull(c.getPrazoPrimeiraResposta());
        }
        verifyNoInteractions(empresas,padroes);
    }
}
