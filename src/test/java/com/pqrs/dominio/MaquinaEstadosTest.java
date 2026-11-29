package com.pqrs.dominio;

import static org.junit.jupiter.api.Assertions.*;

import com.pqrs.dominio.MaquinaEstados.Contexto;
import java.util.List;
import org.junit.jupiter.api.Test;

class MaquinaEstadosTest {
    private static final Contexto SIN_NADA = new Contexto(false, false, false);
    private static final Contexto VALIDADA_Y_ASIGNADA = new Contexto(true, true, false);
    private static final Contexto CON_RESPUESTA = new Contexto(true, true, true);

    @Test
    void flujoFelizCompleto() {
        MaquinaEstados.validar(Estado.RADICADA, Estado.ASIGNADA, Rol.ANALISTA, VALIDADA_Y_ASIGNADA);
        MaquinaEstados.validar(Estado.ASIGNADA, Estado.EN_GESTION, Rol.RESPONSABLE, VALIDADA_Y_ASIGNADA);
        MaquinaEstados.validar(Estado.EN_GESTION, Estado.RESPONDIDA, Rol.RESPONSABLE, CON_RESPUESTA);
        MaquinaEstados.validar(Estado.RESPONDIDA, Estado.CERRADA, Rol.RESPONSABLE, CON_RESPUESTA);
    }

    @Test
    void noSePuedeSaltarEtapas_yaNoSeCierraSinAsignar() {
        // Bug del prototipo: "En revisión" → "Cerrada" sin responsable.
        assertThrows(ReglaNegocioException.class,
            () -> MaquinaEstados.validar(Estado.RADICADA, Estado.CERRADA, Rol.RESPONSABLE, CON_RESPUESTA));
        assertThrows(ReglaNegocioException.class,
            () -> MaquinaEstados.validar(Estado.ASIGNADA, Estado.RESPONDIDA, Rol.RESPONSABLE, CON_RESPUESTA));
    }

    @Test
    void noSePuedeRetroceder() {
        // Bug del prototipo: el admin devolvía el estado y borraba la respuesta.
        assertThrows(ReglaNegocioException.class,
            () -> MaquinaEstados.validar(Estado.CERRADA, Estado.RADICADA, Rol.ADMIN, CON_RESPUESTA));
        assertThrows(ReglaNegocioException.class,
            () -> MaquinaEstados.validar(Estado.RESPONDIDA, Estado.EN_GESTION, Rol.RESPONSABLE, CON_RESPUESTA));
        assertThrows(ReglaNegocioException.class,
            () -> MaquinaEstados.validar(Estado.EN_GESTION, Estado.ASIGNADA, Rol.RESPONSABLE, CON_RESPUESTA));
    }

    @Test
    void respondidaYCerradaExigenRespuesta() {
        ReglaNegocioException e = assertThrows(ReglaNegocioException.class,
            () -> MaquinaEstados.validar(Estado.EN_GESTION, Estado.RESPONDIDA, Rol.RESPONSABLE, VALIDADA_Y_ASIGNADA));
        assertTrue(e.getMessage().contains("sin una respuesta"));
        assertThrows(ReglaNegocioException.class,
            () -> MaquinaEstados.validar(Estado.RESPONDIDA, Estado.CERRADA, Rol.RESPONSABLE, VALIDADA_Y_ASIGNADA));
    }

    @Test
    void asignarExigeValidacionYAsignacion() {
        assertThrows(ReglaNegocioException.class,
            () -> MaquinaEstados.validar(Estado.RADICADA, Estado.ASIGNADA, Rol.ANALISTA, SIN_NADA));
        assertThrows(ReglaNegocioException.class,
            () -> MaquinaEstados.validar(Estado.RADICADA, Estado.ASIGNADA, Rol.ANALISTA, new Contexto(true, false, false)));
    }

    @Test
    void rechazarSoloSiNoEstaValidada() {
        MaquinaEstados.validar(Estado.RADICADA, Estado.RECHAZADA, Rol.ANALISTA, SIN_NADA);
        assertThrows(ReglaNegocioException.class,
            () -> MaquinaEstados.validar(Estado.RADICADA, Estado.RECHAZADA, Rol.ANALISTA, new Contexto(true, false, false)));
    }

    @Test
    void cadaRolSoloHaceLoSuyo() {
        assertThrows(ProhibidoException.class,
            () -> MaquinaEstados.validar(Estado.RADICADA, Estado.ASIGNADA, Rol.RESPONSABLE, VALIDADA_Y_ASIGNADA));
        assertThrows(ProhibidoException.class,
            () -> MaquinaEstados.validar(Estado.ASIGNADA, Estado.EN_GESTION, Rol.ANALISTA, VALIDADA_Y_ASIGNADA));
        assertThrows(ProhibidoException.class,
            () -> MaquinaEstados.validar(Estado.RESPONDIDA, Estado.CERRADA, Rol.SUPERVISOR, CON_RESPUESTA));
    }

    @Test
    void estadosFinalesNoTienenSalida() {
        assertTrue(MaquinaEstados.siguientes(Estado.CERRADA, Rol.RESPONSABLE).isEmpty());
        assertTrue(MaquinaEstados.siguientes(Estado.RECHAZADA, Rol.ANALISTA).isEmpty());
    }

    @Test
    void siguientesParaLaUi() {
        assertEquals(List.of(Estado.ASIGNADA, Estado.RECHAZADA), MaquinaEstados.siguientes(Estado.RADICADA, Rol.ANALISTA));
        assertEquals(List.of(Estado.EN_GESTION), MaquinaEstados.siguientes(Estado.ASIGNADA, Rol.RESPONSABLE));
        assertTrue(MaquinaEstados.siguientes(Estado.ASIGNADA, Rol.SUPERVISOR).isEmpty());
    }

    @Test
    void reasignarMientrasElCasoSigueEnElArea() {
        assertTrue(MaquinaEstados.puedeReasignar(Estado.ASIGNADA));
        assertTrue(MaquinaEstados.puedeReasignar(Estado.EN_GESTION));
        assertFalse(MaquinaEstados.puedeReasignar(Estado.RADICADA));
        assertFalse(MaquinaEstados.puedeReasignar(Estado.RESPONDIDA));
        assertFalse(MaquinaEstados.puedeReasignar(Estado.CERRADA));
    }

    @Test
    void parseaEtiquetasConTildes() {
        assertEquals(Estado.EN_GESTION, Estado.parsear("En Gestión").orElseThrow());
        assertEquals(Estado.EN_GESTION, Estado.parsear("EN_GESTION").orElseThrow());
        assertEquals(TipoPqrs.PETICION, TipoPqrs.parsear("Petición").orElseThrow());
        assertEquals(TipoPqrs.PETICION, TipoPqrs.parsear("peticion").orElseThrow());
        assertTrue(Prioridad.parsear("urgente").isEmpty());
    }
}
