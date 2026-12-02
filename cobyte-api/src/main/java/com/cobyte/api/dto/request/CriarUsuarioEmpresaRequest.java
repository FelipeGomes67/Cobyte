package com.cobyte.api.dto.request;
import com.cobyte.api.model.enums.PerfilUsuario;
import jakarta.validation.constraints.*;
public record CriarUsuarioEmpresaRequest(@NotBlank @Size(max=255) String nome,
        @NotBlank @Email @Size(max=255) String email,
        @NotBlank @Size(min=8,max=72) String senha, @NotNull PerfilUsuario perfil) {}
