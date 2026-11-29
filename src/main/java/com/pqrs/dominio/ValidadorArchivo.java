package com.pqrs.dominio;

import java.util.Optional;

/** Reglas de adjuntos (acta HU-01): imagen o PDF, máximo 5 MB. Se valida por CONTENIDO, no por extensión. */
public final class ValidadorArchivo {
    private ValidadorArchivo() {}

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    public static final int MAX_CANTIDAD = 3;

    /** Detecta el tipo real mirando los primeros bytes ("magic bytes"). */
    public static Optional<String> detectarTipo(byte[] b) {
        if (b == null) return Optional.empty();
        if (b.length >= 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-')
            return Optional.of("application/pdf");
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
            && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A)
            return Optional.of("image/png");
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF)
            return Optional.of("image/jpeg");
        return Optional.empty();
    }

    public static String validarCantidad(int n) {
        if (n == 0) return "Debes adjuntar al menos un archivo como evidencia.";
        if (n > MAX_CANTIDAD) return "Máximo " + MAX_CANTIDAD + " archivos.";
        return null;
    }

    /** @return mensaje de error, o null si el archivo es válido. */
    public static String validar(String nombre, byte[] contenido) {
        String n = nombreSeguro(nombre);
        if (contenido == null || contenido.length == 0) return "\"" + n + "\": el archivo está vacío.";
        if (contenido.length > MAX_BYTES) return "\"" + n + "\" supera los 5 MB.";
        if (detectarTipo(contenido).isEmpty()) return "\"" + n + "\": solo se permite JPG, PNG o PDF.";
        return null;
    }

    /** Quita rutas ("../../x"), caracteres de control y limita el largo. Solo para mostrar/guardar el nombre. */
    public static String nombreSeguro(String nombre) {
        String n = nombre == null ? "" : nombre.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").trim();
        if (n.isEmpty()) n = "archivo";
        if (n.length() > 150) n = n.substring(n.length() - 150);
        return n;
    }
}
