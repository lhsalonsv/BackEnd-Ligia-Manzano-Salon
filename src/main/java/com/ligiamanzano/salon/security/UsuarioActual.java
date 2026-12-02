package com.ligiamanzano.salon.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

public final class UsuarioActual {

    private UsuarioActual() {}

    public static int id() {
        return buscar().orElseThrow(() -> new IllegalStateException("Esta operación necesita un usuario con sesión"));
    }

    public static Optional<Integer> buscar() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UsuarioAutenticado u) {
            return Optional.of(u.idUsuario());
        }
        return Optional.empty();
    }
}