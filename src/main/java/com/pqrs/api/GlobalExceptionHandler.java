package com.pqrs.api;

import com.pqrs.dominio.NoEncontradoException;
import com.pqrs.dominio.ProhibidoException;
import com.pqrs.dominio.ReglaNegocioException;
import com.pqrs.dominio.ValidacionException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/** Todos los errores salen como JSON: { "error": "mensaje", "campos": { campo: mensaje } }. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static ResponseEntity<Map<String, Object>> cuerpo(HttpStatus s, String mensaje, Map<String, String> campos) {
        return ResponseEntity.status(s).body(Map.of("error", mensaje, "campos", campos));
    }

    @ExceptionHandler(ValidacionException.class)
    public ResponseEntity<Map<String, Object>> validacion(ValidacionException e) {
        return cuerpo(HttpStatus.BAD_REQUEST, "Revisa los datos ingresados.", e.campos());
    }

    @ExceptionHandler(NoEncontradoException.class)
    public ResponseEntity<Map<String, Object>> noEncontrado(NoEncontradoException e) {
        return cuerpo(HttpStatus.NOT_FOUND, e.getMessage(), Map.of());
    }

    @ExceptionHandler(ProhibidoException.class)
    public ResponseEntity<Map<String, Object>> prohibido(ProhibidoException e) {
        return cuerpo(HttpStatus.FORBIDDEN, e.getMessage(), Map.of());
    }

    @ExceptionHandler(ReglaNegocioException.class)
    public ResponseEntity<Map<String, Object>> regla(ReglaNegocioException e) {
        return cuerpo(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage(), Map.of());
    }

    /** Mismo mensaje para usuario inexistente, clave errónea o cuenta desactivada. */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, Object>> autenticacion(AuthenticationException e) {
        return cuerpo(HttpStatus.UNAUTHORIZED, "Correo o contraseña incorrectos.", Map.of());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> demasiadoGrande(MaxUploadSizeExceededException e) {
        return cuerpo(HttpStatus.PAYLOAD_TOO_LARGE, "Un archivo supera el tamaño máximo de 5 MB.", Map.of("evidencia", "Archivo demasiado grande."));
    }
}
