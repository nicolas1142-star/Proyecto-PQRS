package com.pqrs.dominio;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * ÚNICA fuente de verdad sobre qué cambios de estado existen y quién los puede hacer.
 * Sin retrocesos ni saltos. Se ejecuta SIEMPRE en el servidor.
 */
public final class MaquinaEstados {
    private MaquinaEstados() {}

    public record Transicion(Estado desde, Estado hacia, Set<Rol> roles) {}

    /** Lo que el servicio sabe del caso en el momento del cambio. */
    public record Contexto(boolean validada, boolean tieneAsignacion, boolean tieneRespuesta) {}

    // DECISIÓN A CONFIRMAR CON EL CLIENTE: ADMIN y SUPERVISOR solo observan (reportes, alertas);
    // no mueven estados, para no abrir un atajo a la trazabilidad.
    private static final List<Transicion> TRANSICIONES = List.of(
        new Transicion(Estado.RADICADA,   Estado.ASIGNADA,   EnumSet.of(Rol.ANALISTA)),
        new Transicion(Estado.RADICADA,   Estado.RECHAZADA,  EnumSet.of(Rol.ANALISTA)),
        new Transicion(Estado.ASIGNADA,   Estado.EN_GESTION, EnumSet.of(Rol.RESPONSABLE)),
        new Transicion(Estado.EN_GESTION, Estado.RESPONDIDA, EnumSet.of(Rol.RESPONSABLE)),
        new Transicion(Estado.RESPONDIDA, Estado.CERRADA,    EnumSet.of(Rol.RESPONSABLE))
    );

    public static void validar(Estado desde, Estado hacia, Rol rol, Contexto ctx) {
        Transicion t = TRANSICIONES.stream()
            .filter(x -> x.desde() == desde && x.hacia() == hacia)
            .findFirst()
            .orElseThrow(() -> new ReglaNegocioException(
                "Cambio de estado no permitido: " + desde.etiqueta() + " → " + hacia.etiqueta() + "."));

        if (!t.roles().contains(rol))
            throw new ProhibidoException("Tu rol no puede cambiar el estado de " + desde.etiqueta() + " a " + hacia.etiqueta() + ".");

        switch (hacia) {
            case ASIGNADA -> {
                if (!ctx.validada()) throw new ReglaNegocioException("La solicitud debe estar validada antes de asignarla.");
                if (!ctx.tieneAsignacion()) throw new ReglaNegocioException("Se requiere responsable, área y prioridad para asignar.");
            }
            case RECHAZADA -> {
                if (ctx.validada()) throw new ReglaNegocioException("Una solicitud ya validada no puede rechazarse.");
            }
            case RESPONDIDA, CERRADA -> {
                if (!ctx.tieneRespuesta()) throw new ReglaNegocioException("No se puede pasar a " + hacia.etiqueta() + " sin una respuesta registrada.");
            }
            default -> { }
        }
    }

    /** Estados a los que este rol puede mover un caso desde el estado actual (para pintar botones en la UI). */
    public static List<Estado> siguientes(Estado desde, Rol rol) {
        List<Estado> r = new ArrayList<>();
        for (Transicion t : TRANSICIONES) if (t.desde() == desde && t.roles().contains(rol)) r.add(t.hacia());
        return r;
    }

    /** Se puede reasignar mientras el caso siga en manos del área (Asignada o En Gestión), nunca después de responderlo. */
    public static boolean puedeReasignar(Estado actual) { return actual == Estado.ASIGNADA || actual == Estado.EN_GESTION; }
}
