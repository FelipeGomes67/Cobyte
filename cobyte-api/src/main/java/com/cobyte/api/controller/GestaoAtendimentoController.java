package com.cobyte.api.controller;

import com.cobyte.api.config.UsuarioLogado;
import com.cobyte.api.dto.response.*;
import com.cobyte.api.service.GestaoAtendimentoService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;

@RestController @RequestMapping("/api/admin") @RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class GestaoAtendimentoController {
    private final GestaoAtendimentoService gestao;

    @GetMapping("/suportes/desempenho")
    public PaginaResponse<DesempenhoSuporteResponse> desempenho(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "0") int page) {
        return gestao.desempenho(UsuarioLogado.id(jwt), page);
    }

    @GetMapping("/avaliacoes")
    public PaginaResponse<AvaliacaoAdministracaoResponse> avaliacoes(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) Long tecnicoId, @RequestParam(required = false) Integer nota,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
            @RequestParam(defaultValue = "0") int page) {
        return gestao.avaliacoes(UsuarioLogado.id(jwt), tecnicoId, nota, inicio, fim, page);
    }

    @GetMapping("/auditoria")
    public PaginaResponse<RegistroAuditoriaResponse> auditoria(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String entidade, @RequestParam(required = false) Long autorId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
            @RequestParam(defaultValue = "0") int page) {
        return gestao.auditoria(UsuarioLogado.id(jwt), entidade, autorId, inicio, fim, page);
    }
}
