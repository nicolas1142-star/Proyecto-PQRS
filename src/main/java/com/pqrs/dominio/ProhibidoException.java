package com.pqrs.dominio;

/** El rol del actor no permite la acción (HTTP 403). */
public class ProhibidoException extends RuntimeException {
    public ProhibidoException(String mensaje) { super(mensaje); }
}
