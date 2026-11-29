package com.pqrs.dominio;

import java.util.Locale;
import java.util.Optional;

/** Roles internos. El ciudadano NO tiene rol: es público y no inicia sesión. */
public enum Rol {
    ADMIN, SUPERVISOR, ANALISTA, RESPONSABLE;

    public static Optional<Rol> parsear(String valor) {
        if (valor == null) return Optional.empty();
        String n = valor.trim().toUpperCase(Locale.ROOT);
        for (Rol r : values()) if (r.name().equals(n)) return Optional.of(r);
        return Optional.empty();
    }
}
