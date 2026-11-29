package com.pqrs.servicio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Dispara la revisión de alertas al arrancar y cada hora (hora de Colombia). */
@Component
public class AlertaProgramador {
    private static final Logger log = LoggerFactory.getLogger(AlertaProgramador.class);
    private final AlertaServicio alertas;

    public AlertaProgramador(AlertaServicio alertas) { this.alertas = alertas; }

    @EventListener(ApplicationReadyEvent.class)
    public void alArrancar() { revisar(); }

    @Scheduled(cron = "0 0 * * * *", zone = "America/Bogota")
    public void cadaHora() { revisar(); }

    private void revisar() {
        try {
            int n = alertas.generar();
            if (n > 0) log.info("Alertas nuevas generadas: {}", n);
        } catch (RuntimeException e) {
            log.error("Falló la revisión de alertas", e);   // no debe tumbar el arranque
        }
    }
}
