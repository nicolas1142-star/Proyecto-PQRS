package com.pqrs.dominio;

import java.util.Locale;
import java.util.Optional;

public enum TipoPqrs {
    PETICION("Petición"), QUEJA("Queja"), RECLAMO("Reclamo"), SUGERENCIA("Sugerencia");

    private final String etiqueta;
    TipoPqrs(String etiqueta) { this.etiqueta = etiqueta; }
    public String etiqueta() { return etiqueta; }

    /** Acepta "Petición", "peticion" o "PETICION". */
    public static Optional<TipoPqrs> parsear(String valor) {
        String n = Texto.normalizar(valor);
        for (TipoPqrs t : values()) {
            if (Texto.normalizar(t.etiqueta).equals(n) || t.name().toLowerCase(Locale.ROOT).equals(n)) return Optional.of(t);
        }
        return Optional.empty();
    }
}
