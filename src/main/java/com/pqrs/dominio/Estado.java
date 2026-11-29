package com.pqrs.dominio;

import java.util.Optional;

/** Ciclo del acta: Radicada → Asignada → En Gestión → Respondida → Atendida/Cerrada (+ Rechazada, estado final). */
public enum Estado {
    RADICADA("Radicada"), ASIGNADA("Asignada"), EN_GESTION("En Gestión"),
    RESPONDIDA("Respondida"), CERRADA("Atendida / Cerrada"), RECHAZADA("Rechazada");

    private final String etiqueta;
    Estado(String etiqueta) { this.etiqueta = etiqueta; }
    public String etiqueta() { return etiqueta; }

    public boolean esFinal() { return this == CERRADA || this == RECHAZADA; }
    /** ¿El caso sigue corriendo contra el plazo? (en el prototipo anterior: no Respondida/Cerrada). */
    public boolean correPlazo() { return this == ASIGNADA || this == EN_GESTION; }

    public static Optional<Estado> parsear(String valor) {
        String n = Texto.normalizar(valor).replace('_', ' ');   // acepta "EN_GESTION" y "En Gestión"
        for (Estado e : values()) {
            if (Texto.normalizar(e.etiqueta).equals(n) || Texto.normalizar(e.name().replace('_', ' ')).equals(n)) return Optional.of(e);
        }
        return Optional.empty();
    }
}
