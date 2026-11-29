package com.pqrs.dominio;

import static org.junit.jupiter.api.Assertions.*;

import com.pqrs.dominio.SlaCalculator.Semaforo;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SlaCalculatorTest {
    private static final Set<LocalDate> NINGUNO = Set.of();
    private static final LocalDate LUNES = LocalDate.of(2026, 11, 23);

    @Test
    void cincoDiasHabilesDesdeLunesVenceElLunesSiguiente() {
        assertEquals(LocalDate.of(2026, 11, 30), SlaCalculator.sumarDiasHabiles(LUNES, 5, NINGUNO));
    }

    @Test
    void saltaFinesDeSemana() {
        LocalDate viernes = LocalDate.of(2026, 11, 27);
        assertEquals(LocalDate.of(2026, 11, 30), SlaCalculator.sumarDiasHabiles(viernes, 1, NINGUNO));
    }

    @Test
    void saltaFestivos() {
        Set<LocalDate> festivos = Set.of(LocalDate.of(2026, 11, 25));
        assertEquals(LocalDate.of(2026, 12, 1), SlaCalculator.sumarDiasHabiles(LUNES, 5, festivos));
    }

    @Test
    void ceroDiasDevuelveLaMismaFecha() {
        assertEquals(LUNES, SlaCalculator.sumarDiasHabiles(LUNES, 0, NINGUNO));
    }

    @Test
    void semaforo() {
        LocalDate limite = LocalDate.of(2026, 11, 27); // viernes
        assertEquals(Semaforo.EN_TIEMPO, SlaCalculator.semaforo(LUNES, limite, NINGUNO, 2));
        assertEquals(Semaforo.PROXIMO_A_VENCER, SlaCalculator.semaforo(LocalDate.of(2026, 11, 25), limite, NINGUNO, 2));
        assertEquals(Semaforo.PROXIMO_A_VENCER, SlaCalculator.semaforo(limite, limite, NINGUNO, 2)); // vence hoy
        assertEquals(Semaforo.VENCIDO, SlaCalculator.semaforo(LocalDate.of(2026, 11, 28), limite, NINGUNO, 2));
    }

    @Test
    void diasDeRetrasoSonHabiles() {
        LocalDate limite = LocalDate.of(2026, 11, 27); // viernes
        assertEquals(0, SlaCalculator.diasRetraso(limite, limite, NINGUNO));
        assertEquals(2, SlaCalculator.diasRetraso(LocalDate.of(2026, 12, 1), limite, NINGUNO));
    }

    @Test
    void rechazaDiasNegativos() {
        assertThrows(IllegalArgumentException.class, () -> SlaCalculator.sumarDiasHabiles(LUNES, -1, NINGUNO));
    }
}
