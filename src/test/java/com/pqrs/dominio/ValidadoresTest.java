package com.pqrs.dominio;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ValidadoresTest {
    private static final byte[] PDF = "%PDF-1.7\n...".getBytes();
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0};
    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0};

    @Test
    void detectaTiposPorContenido() {
        assertEquals("application/pdf", ValidadorArchivo.detectarTipo(PDF).orElseThrow());
        assertEquals("image/png", ValidadorArchivo.detectarTipo(PNG).orElseThrow());
        assertEquals("image/jpeg", ValidadorArchivo.detectarTipo(JPG).orElseThrow());
        assertTrue(ValidadorArchivo.detectarTipo("MZ-ejecutable".getBytes()).isEmpty());
    }

    @Test
    void unEjecutableRenombradoComoPdfSeRechaza() {
        assertNotNull(ValidadorArchivo.validar("factura.pdf", "MZ\u0090\u0000 no es pdf".getBytes()));
    }

    @Test
    void aceptaArchivosValidos() {
        assertNull(ValidadorArchivo.validar("a.pdf", PDF));
        assertNull(ValidadorArchivo.validar("a.png", PNG));
    }

    @Test
    void rechazaVacioYGrande() {
        assertNotNull(ValidadorArchivo.validar("a.pdf", new byte[0]));
        byte[] grande = new byte[(int) ValidadorArchivo.MAX_BYTES + 1];
        System.arraycopy(PDF, 0, grande, 0, PDF.length);
        assertTrue(ValidadorArchivo.validar("a.pdf", grande).contains("5 MB"));
    }

    @Test
    void cantidadDeArchivos() {
        assertNotNull(ValidadorArchivo.validarCantidad(0));
        assertNull(ValidadorArchivo.validarCantidad(3));
        assertNotNull(ValidadorArchivo.validarCantidad(4));
    }

    @Test
    void nombreSeguroQuitaRutas() {
        assertEquals("passwd", ValidadorArchivo.nombreSeguro("../../etc/passwd"));
        assertEquals("x.pdf", ValidadorArchivo.nombreSeguro("C:\\Users\\yo\\x.pdf"));
        assertEquals("archivo", ValidadorArchivo.nombreSeguro("   "));
    }

    @Test
    void solicitudValida() {
        assertTrue(ValidadorSolicitud.validar("Queja", "Juan Pérez", "j@x.com", "Descripción suficientemente larga.").isEmpty());
    }

    @Test
    void solicitudInvalidaReportaCadaCampo() {
        Map<String, String> e = ValidadorSolicitud.validar("Inventado", " ", "no-es-correo", "corta");
        assertEquals(4, e.size());
        assertTrue(e.containsKey("tipo") && e.containsKey("nombre") && e.containsKey("email") && e.containsKey("descripcion"));
    }

    @Test
    void faltantesParaElAnalista() {
        assertTrue(ValidadorSolicitud.faltantes("Ana", "a@b.co", "Descripción suficientemente larga.", 1).isEmpty());
        assertEquals(2, ValidadorSolicitud.faltantes("Ana", "a@b.co", "Muy corta", 0).size());
    }

    @Test
    void enmascaraNombres() {
        assertEquals("Juan P**** G****", EnmascaradorNombre.enmascarar("Juan Pérez Gómez"));
        assertEquals("An****", EnmascaradorNombre.enmascarar("Ana"));
        assertEquals("", EnmascaradorNombre.enmascarar("  "));
    }

    @Test
    void formatoDeRadicado() {
        assertEquals("PQRS-2026-000007", FormatoRadicado.formatear(2026, 7));
        assertTrue(FormatoRadicado.esValido(FormatoRadicado.normalizar("  pqrs-2026-000001 ")));
        assertFalse(FormatoRadicado.esValido("PQRS-26-1"));
        assertFalse(FormatoRadicado.esValido("1; DROP TABLE pqrs"));
    }
}
