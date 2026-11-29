package com.pqrs.dominio;

import java.util.Map;

/** Datos de entrada inválidos, por campo (HTTP 400). */
public class ValidacionException extends RuntimeException {
    private final Map<String, String> campos;
    public ValidacionException(Map<String, String> campos) {
        super("Datos inválidos");
        this.campos = Map.copyOf(campos);
    }
    public ValidacionException(String campo, String mensaje) { this(Map.of(campo, mensaje)); }
    public Map<String, String> campos() { return campos; }
}
