package com.pqrs.dominio;

import static org.junit.jupiter.api.Assertions.*;

import com.pqrs.dominio.CumplimientoSla.Evaluacion;
import com.pqrs.dominio.CumplimientoSla.Resultado;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ReportesDominioTest {
    private static final Set<LocalDate> NINGUNO = Set.of();
    private static final LocalDate LIMITE = LocalDate.of(2026, 11, 27);   // viernes

    @Test
    void respondidoAntesDelLimiteCumple() {
        Evaluacion e = CumplimientoSla.evaluar(Estado.CERRADA, LIMITE, LocalDate.of(2026, 11, 26), LocalDate.of(2026, 12, 10), NINGUNO);
        assertEquals(Resultado.CUMPLIDO, e.resultado());
        assertEquals(Resultado.CUMPLIDO, CumplimientoSla.evaluar(Estado.RESPONDIDA, LIMITE, LIMITE, LIMITE, NINGUNO).resultado());
    }

    @Test
    void respondidoTardeIncumpleConDiasHabilesDeRetraso() {
        Evaluacion e = CumplimientoSla.evaluar(Estado.CERRADA, LIMITE, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10), NINGUNO);
        assertEquals(Resultado.INCUMPLIDO, e.resultado());
        assertEquals(2, e.diasRetraso());   // lun 30 y mar 1
    }

    @Test
    void abiertoVencidoIncumpleYAbiertoEnPlazoEstaEnCurso() {
        assertEquals(Resultado.INCUMPLIDO, CumplimientoSla.evaluar(Estado.EN_GESTION, LIMITE, null, LocalDate.of(2026, 12, 1), NINGUNO).resultado());
        assertEquals(Resultado.EN_CURSO, CumplimientoSla.evaluar(Estado.EN_GESTION, LIMITE, null, LIMITE, NINGUNO).resultado());
    }

    @Test
    void rechazadasYSinPlazoNoAplican() {
        assertEquals(Resultado.NO_APLICA, CumplimientoSla.evaluar(Estado.RECHAZADA, null, null, LIMITE, NINGUNO).resultado());
        assertEquals(Resultado.NO_APLICA, CumplimientoSla.evaluar(Estado.RADICADA, null, null, LIMITE, NINGUNO).resultado());
    }

    @Test
    void politicaDeClaves() {
        assertNotNull(ValidadorClave.validar("corta1"));
        assertNotNull(ValidadorClave.validar("sololetrasaqui"));
        assertNotNull(ValidadorClave.validar("123456789"));
        assertNotNull(ValidadorClave.validar(null));
        assertNotNull(ValidadorClave.validar("a1".repeat(40)));   // > 72 bytes
        assertNull(ValidadorClave.validar("Segura123"));
    }

    @Test
    void csvNeutralizaFormulasYEscapaSeparadores() {
        assertEquals("'=SUMA(A1)", Csv.celda("=SUMA(A1)"));
        assertEquals("'@cmd", Csv.celda("@cmd"));
        assertEquals("\"a;b\"", Csv.celda("a;b"));
        assertEquals("\"di \"\"hola\"\"\"", Csv.celda("di \"hola\""));
        assertEquals("linea1 linea2", Csv.celda("linea1\nlinea2"));
        assertEquals("", Csv.celda(null));
    }

    @Test
    void csvTrAeBomYEncabezado() {
        String doc = Csv.documento(List.of("A", "B"), List.of(List.of("1", "x;y")));
        assertTrue(doc.startsWith("\uFEFFA;B\r\n"));
        assertTrue(doc.contains("1;\"x;y\"\r\n"));
    }

    @Test
    void rolParsea() {
        assertEquals(Rol.ANALISTA, Rol.parsear(" analista ").orElseThrow());
        assertTrue(Rol.parsear("root").isEmpty());
    }
}
