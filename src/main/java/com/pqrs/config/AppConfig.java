package com.pqrs.config;

import com.pqrs.dominio.CifradoAesGcm;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AppConfig {

    /** Un solo reloj para toda la app (zona de Colombia); en pruebas se puede reemplazar por uno fijo. */
    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("America/Bogota"));
    }

    @Bean
    public CifradoAesGcm cifradoAdjuntos(@Value("${pqrs.adjuntos.clave-base64:}") String claveBase64) {
        if (claveBase64 == null || claveBase64.isBlank()) {
            throw new IllegalStateException(
                "Falta la clave de cifrado de adjuntos. Defina PQRS_CLAVE_ADJUNTOS (genérela con: openssl rand -base64 32).");
        }
        return CifradoAesGcm.desdeBase64(claveBase64);
    }
}
