package com.pqrs.dominio;

/** No existe el recurso, o el actor no tiene derecho a saber que existe (HTTP 404). */
public class NoEncontradoException extends RuntimeException {
    public NoEncontradoException(String mensaje) { super(mensaje); }
}
