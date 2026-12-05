package com.cobyte.api.controller;
import com.cobyte.api.config.UsuarioLogado;
import com.cobyte.api.service.ConsultaChamadosService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import jakarta.validation.constraints.*;
import java.util.*;

@RestController @RequestMapping("/api/chamados") @RequiredArgsConstructor
@PreAuthorize("hasAnyRole('CLIENTE','SUPORTE','ADMIN')")
public class ConsultaChamadosController {
    private final ConsultaChamadosService consulta;
    @GetMapping("/listagem")
    public ConsultaChamadosService.Listagem listar(@AuthenticationPrincipal Jwt jwt,
        @RequestParam(defaultValue="ativos") String visao, @RequestParam Map<String,String> filtros,
        @RequestParam(defaultValue="0") @Min(0) int page, @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        return consulta.listar(UsuarioLogado.id(jwt),visao,filtros,page,size);
    }
    @io.swagger.v3.oas.annotations.Operation(summary = "Resumo dos chamados para indicadores",
        description = "Projecao da empresa autorizada, incluindo historicoStatus (anterior, status, alteradoEm) para reconstruir saldos mensais. Sem mensagens, observacoes do historico ou dados de outras empresas.")
    @GetMapping("/resumo-listagem")
    public List<Map<String,Object>> resumo(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="pessoal") String escopo) {
        return consulta.resumo(UsuarioLogado.id(jwt),escopo);
    }
    @GetMapping("/revisao")
    public Map<String,String> revisao(@AuthenticationPrincipal Jwt jwt) { return consulta.revisao(UsuarioLogado.id(jwt)); }
}
