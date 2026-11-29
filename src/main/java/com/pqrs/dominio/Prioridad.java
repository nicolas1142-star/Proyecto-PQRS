package com.pqrs.dominio;

import java.util.Locale;
import java.util.Optional;

public enum Prioridad {
    ALTA("Alta"), MEDIA("Media"), BAJA("Baja");

    private final String etiqueta;
    Prioridad(String etiqueta) { this.etiqueta = etiqueta; }
    public String etiqueta() { return etiqueta; }

    public static Optional<Prioridad> parsear(String valor) {
        String n = Texto.normalizar(valor);
        for (Prioridad p : values()) {
            if (Texto.normalizar(p.etiqueta).equals(n) || p.name().toLowerCase(Locale.ROOT).equals(n)) return Optional.of(p);
        }
        return Optional.empty();
    }
}
