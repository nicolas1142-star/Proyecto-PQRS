package com.pqrs.servicio;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consecutivo anual sin duplicados ni errores bajo concurrencia.
 *
 * Una SOLA sentencia atómica (INSERT ... ON DUPLICATE KEY UPDATE) toma el bloqueo exclusivo de la fila
 * hasta el commit: las radicaciones simultáneas se turnan. Si la transacción se revierte, el consecutivo
 * también (no hay huecos).
 *
 * OJO: la versión anterior (INSERT IGNORE + UPDATE) provocaba deadlocks (error 1213) en la prueba con
 * 20 sesiones concurrentes contra MySQL 8: 180 de 200 radicaciones fallaban. No volver a ese patrón.
 */
@Component
public class SecuenciaRadicado {

    @PersistenceContext
    private EntityManager em;

    @Transactional(propagation = Propagation.MANDATORY)
    public int siguiente(int anio) {
        em.createNativeQuery(
                "INSERT INTO radicado_secuencia (anio, ultimo) VALUES (?1, 1) ON DUPLICATE KEY UPDATE ultimo = ultimo + 1")
            .setParameter(1, anio).executeUpdate();
        Number n = (Number) em.createNativeQuery("SELECT ultimo FROM radicado_secuencia WHERE anio = ?1")
            .setParameter(1, anio).getSingleResult();
        return n.intValue();
    }
}
