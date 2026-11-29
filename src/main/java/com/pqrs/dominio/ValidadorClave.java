package com.pqrs.dominio;

/** Misma política que validarCuenta() del prototipo (mínimo 8, letras y números) + tope de BCrypt (72 bytes). */
public final class ValidadorClave {
    private ValidadorClave() {}

    /** @return mensaje de error, o null si la clave es aceptable. */
    public static String validar(String clave) {
        if (clave == null || clave.length() < 8) return "La contraseña debe tener mínimo 8 caracteres.";
        if (clave.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) return "La contraseña es demasiado larga (máximo 72 bytes).";
        if (!clave.matches(".*\\p{L}.*") || !clave.matches(".*\\d.*")) return "La contraseña debe tener letras y números.";
        return null;
    }
}
