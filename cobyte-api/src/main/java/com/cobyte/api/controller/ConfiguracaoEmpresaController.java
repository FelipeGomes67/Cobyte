package com.cobyte.api.controller;

import com.cobyte.api.config.UsuarioLogado;
import com.cobyte.api.dto.request.*;
import com.cobyte.api.dto.response.*;
import com.cobyte.api.model.enums.Prioridade;
import com.cobyte.api.service.ConfiguracaoEmpresaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/admin/empresa")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class ConfiguracaoEmpresaController {
    private final ConfiguracaoEmpresaService service;

    @GetMapping("/assistente")
    public com.cobyte.api.dto.DadosAssistenteEmpresa assistente(@AuthenticationPrincipal Jwt jwt) {
        return service.assistente(UsuarioLogado.id(jwt));
    }
    @PutMapping("/assistente")
    public com.cobyte.api.dto.DadosAssistenteEmpresa assistente(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody com.cobyte.api.dto.DadosAssistenteEmpresa dados) {
        return service.assistente(UsuarioLogado.id(jwt), dados);
    }

    @GetMapping("/instrucoes-ia")
    public InstrucoesIaEmpresaResponse instrucoes(@AuthenticationPrincipal Jwt jwt) {
        return service.instrucoes(UsuarioLogado.id(jwt));
    }
    @PutMapping("/instrucoes-ia")
    public InstrucoesIaEmpresaResponse instrucoes(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AtualizarInstrucoesIaRequest request) {
        return service.instrucoes(UsuarioLogado.id(jwt), request);
    }
    @PostMapping("/instrucoes-ia/gerar")
    @io.swagger.v3.oas.annotations.Operation(summary = "Gerar sugestão de diretrizes da empresa",
            description = "Somente ADMIN da empresa autenticada. Não salva as diretrizes; exige revisão e PUT posterior.")
    public InstrucoesIaGeradasResponse gerar(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody GerarInstrucoesIaRequest request) {
        return service.gerarInstrucoes(UsuarioLogado.id(jwt), request);
    }

    @GetMapping("/politicas-sla")
    public List<PoliticaSlaEmpresaResponse> politicas(@AuthenticationPrincipal Jwt jwt) {
        return service.politicas(UsuarioLogado.id(jwt));
    }
    @PutMapping("/politicas-sla/{prioridade}")
    public PoliticaSlaEmpresaResponse configurar(@AuthenticationPrincipal Jwt jwt, @PathVariable Prioridade prioridade,
            @Valid @RequestBody AtualizarPoliticaSlaRequest request) {
        return service.configurar(UsuarioLogado.id(jwt), prioridade, request);
    }
    @DeleteMapping("/politicas-sla/{prioridade}")
    public PoliticaSlaEmpresaResponse restaurar(@AuthenticationPrincipal Jwt jwt, @PathVariable Prioridade prioridade) {
        return service.restaurar(UsuarioLogado.id(jwt), prioridade);
    }
}
