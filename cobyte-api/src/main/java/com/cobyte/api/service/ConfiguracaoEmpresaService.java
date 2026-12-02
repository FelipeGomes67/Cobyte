package com.cobyte.api.service;

import com.cobyte.api.dto.request.*;
import com.cobyte.api.dto.response.*;
import com.cobyte.api.model.entity.Empresa;
import com.cobyte.api.model.entity.EmpresaPoliticaSla;
import com.cobyte.api.model.enums.Prioridade;
import com.cobyte.api.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Transactional(readOnly = true)
public class ConfiguracaoEmpresaService {
    private final EscopoEmpresaService escopo;
    private final EmpresaRepository empresas;
    private final EmpresaPoliticaSlaRepository politicas;
    private final PoliticaSlaService sla;
    private final GeradorDiretrizesIaService gerador;
    private final UsuarioRepository usuarios;

    public com.cobyte.api.dto.DadosAssistenteEmpresa assistente(Long usuarioId) {
        var empresa = empresas.findById(escopo.empresaId(usuarioId)).orElseThrow();
        return com.cobyte.api.dto.DadosAssistenteEmpresa.from(empresa.getAssistente());
    }

    @Transactional
    public com.cobyte.api.dto.DadosAssistenteEmpresa assistente(Long usuarioId, com.cobyte.api.dto.DadosAssistenteEmpresa dados) {
        var empresa = bloquear(usuarioId);
        empresa.setAssistente(com.cobyte.api.model.entity.AssistenteEmpresa.builder()
                .ramo(dados.ramo()).ramoOutro(dados.ramoOutro()).regimeOperacao(dados.regimeOperacao())
                .sistemasCriticos(dados.sistemasCriticos()).sistemasInternos(dados.sistemasInternos())
                .informacoesAdicionais(dados.informacoesAdicionais()).build());
        empresas.flush();
        return com.cobyte.api.dto.DadosAssistenteEmpresa.from(empresa.getAssistente());
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public InstrucoesIaGeradasResponse gerarInstrucoes(Long usuarioId, GerarInstrucoesIaRequest request) {
        Long empresaId = validarGeracao(usuarioId);
        String texto = gerador.gerar(request.descricaoNegocio());
        if (!empresaId.equals(validarGeracao(usuarioId)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Vínculo da empresa alterado durante a geração");
        return new InstrucoesIaGeradasResponse(texto);
    }

    private Long validarGeracao(Long usuarioId) {
        Long empresaId = escopo.empresaId(usuarioId);
        var usuario = usuarios.findById(usuarioId).orElseThrow();
        if (usuario.getPerfil() != com.cobyte.api.model.enums.PerfilUsuario.ADMIN || !usuario.isAprovado()
                || !empresaId.equals(escopo.empresaId(usuario)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A geração exige ADMIN ativo da empresa");
        var empresa = empresas.findById(empresaId).orElseThrow();
        if (!empresa.isAtiva()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Empresa inativa");
        return empresaId;
    }

    public InstrucoesIaEmpresaResponse instrucoes(Long usuarioId) {
        var e = empresas.findById(escopo.empresaId(usuarioId)).orElseThrow();
        return new InstrucoesIaEmpresaResponse(e.getId(), e.getInstrucoesIa());
    }

    @Transactional
    public InstrucoesIaEmpresaResponse instrucoes(Long usuarioId, AtualizarInstrucoesIaRequest request) {
        var e = bloquear(usuarioId);
        String texto = request.instrucoesIa().trim();
        e.setInstrucoesIa(texto.isEmpty() ? null : texto);
        return new InstrucoesIaEmpresaResponse(e.getId(), e.getInstrucoesIa());
    }

    public List<PoliticaSlaEmpresaResponse> politicas(Long usuarioId) {
        Long empresaId = escopo.empresaId(usuarioId);
        return Arrays.stream(Prioridade.values()).map(p -> resposta(empresaId, p)).toList();
    }

    @Transactional
    public PoliticaSlaEmpresaResponse configurar(Long usuarioId, Prioridade prioridade, AtualizarPoliticaSlaRequest request) {
        exigirPrioridade(prioridade);
        var e = bloquear(usuarioId);
        var p = politicas.findByEmpresaIdAndPrioridade(e.getId(), prioridade)
                .orElseGet(() -> EmpresaPoliticaSla.builder().empresa(e).prioridade(prioridade).build());
        p.setMinutosPrimeiraResposta(request.minutosPrimeiraResposta());
        p.setMinutosResolucao(request.minutosResolucao());
        politicas.saveAndFlush(p);
        return resposta(e.getId(), prioridade);
    }

    @Transactional
    public PoliticaSlaEmpresaResponse restaurar(Long usuarioId, Prioridade prioridade) {
        exigirPrioridade(prioridade);
        var e = bloquear(usuarioId);
        politicas.findByEmpresaIdAndPrioridade(e.getId(), prioridade).ifPresent(politicas::delete);
        politicas.flush();
        return resposta(e.getId(), prioridade);
    }

    private PoliticaSlaEmpresaResponse resposta(Long empresaId, Prioridade prioridade) {
        var p = sla.resolver(empresaId, prioridade);
        return new PoliticaSlaEmpresaResponse(prioridade, p.minutosPrimeiraResposta(), p.minutosResolucao(), p.personalizada());
    }

    private Empresa bloquear(Long usuarioId) {
        var e = empresas.buscarParaAdministracao(escopo.empresaId(usuarioId)).orElseThrow();
        if (!e.isAtiva()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Empresa inativa");
        return e;
    }

    private void exigirPrioridade(Prioridade p) {
        if (p == null || p == Prioridade.MELHORIA)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Melhoria permanece sem SLA");
    }
}
