package com.cobyte.api.controller;

import com.cobyte.api.dto.request.CadastrarEmpresaRequest;
import com.cobyte.api.dto.request.CriarAdministradorInicialRequest;
import com.cobyte.api.dto.response.*;
import com.cobyte.api.repository.EmpresaRepository;
import com.cobyte.api.service.PerfilService;
import com.cobyte.api.service.SuperAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/super-admin/empresas")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class SuperAdminController {
    private final EmpresaRepository empresas;
    private final PerfilService perfil;
    private final SuperAdminService service;

    @GetMapping
    @Transactional(readOnly = true)
    public PaginaResponse<AdminController.EmpresaAdministracao> listar(@RequestParam(defaultValue = "0") int page) {
        return PaginaResponse.from(empresas.findAll(PageRequest.of(Math.max(0, page), 20, Sort.by("nome", "id")))
                .map(e -> new AdminController.EmpresaAdministracao(e.getId(), e.getNome(), e.getCnpj(), e.isAtiva())));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmpresaResumoResponse cadastrar(@Valid @RequestBody CadastrarEmpresaRequest request) {
        return perfil.cadastrarEmpresa(request);
    }

    @PostMapping("/{empresaId}/administrador-inicial")
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioResponse administradorInicial(@PathVariable Long empresaId,
            @Valid @RequestBody CriarAdministradorInicialRequest request) {
        return service.criarAdministradorInicial(empresaId, request);
    }
}
