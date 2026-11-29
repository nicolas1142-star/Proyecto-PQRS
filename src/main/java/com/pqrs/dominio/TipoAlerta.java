package com.pqrs.dominio;

public enum TipoAlerta {
    PROXIMO_A_VENCER("Próximo a vencer"), VENCIDA("Vencida");

    private final String etiqueta;
    TipoAlerta(String etiqueta) { this.etiqueta = etiqueta; }
    public String etiqueta() { return etiqueta; }
}
