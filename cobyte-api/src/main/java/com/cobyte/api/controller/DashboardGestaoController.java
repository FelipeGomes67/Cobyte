package com.cobyte.api.controller;
import com.cobyte.api.config.UsuarioLogado;
import com.cobyte.api.service.DashboardGestaoService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

@RestController @RequestMapping("/api/admin/dashboard") @RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class DashboardGestaoController {
    private final DashboardGestaoService dashboard;
    @GetMapping
    public DashboardGestaoService.Dashboard obter(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="30") int dias) {
        return dashboard.obter(UsuarioLogado.id(jwt),dias);
    }
}
