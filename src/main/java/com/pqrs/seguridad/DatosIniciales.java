package com.pqrs.seguridad;

import com.pqrs.dominio.Rol;
import com.pqrs.modelo.Area;
import com.pqrs.modelo.Usuario;
import com.pqrs.repositorio.AreaRepository;
import com.pqrs.repositorio.UsuarioRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Crea los usuarios de partida SOLO si la tabla está vacía y hay una clave inicial configurada
 * (variable PQRS_CLAVE_INICIAL). Las contraseñas nunca viajan en el código del frontend.
 */
@Component
public class DatosIniciales implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DatosIniciales.class);

    private final UsuarioRepository usuarios;
    private final AreaRepository areas;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final String claveInicial;

    public DatosIniciales(UsuarioRepository usuarios, AreaRepository areas, PasswordEncoder encoder, Clock clock,
                          @Value("${pqrs.inicial.clave:}") String claveInicial) {
        this.usuarios = usuarios;
        this.areas = areas;
        this.encoder = encoder;
        this.clock = clock;
        this.claveInicial = claveInicial;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (usuarios.count() > 0) return;
        if (claveInicial == null || claveInicial.isBlank()) {
            log.warn("No hay usuarios y PQRS_CLAVE_INICIAL está vacía: no se crearon usuarios iniciales.");
            return;
        }
        crear("Administrador", "admin@pqrs.com", Rol.ADMIN, null);
        crear("Supervisor General", "supervisor@pqrs.com", Rol.SUPERVISOR, null);
        crear("Analista de PQRS", "analista@pqrs.com", Rol.ANALISTA, null);
        crear("María López", "responsable1@pqrs.com", Rol.RESPONSABLE, "Atención al Cliente");
        crear("Carlos Gómez", "responsable2@pqrs.com", Rol.RESPONSABLE, "Facturación");
        crear("Laura Rojas", "responsable3@pqrs.com", Rol.RESPONSABLE, "Soporte Técnico");
        log.warn("Usuarios iniciales creados con la clave inicial configurada. Cámbiela antes de producción.");
    }

    private void crear(String nombre, String email, Rol rol, String nombreArea) {
        Area area = nombreArea == null ? null : areas.findByNombre(nombreArea).orElse(null);
        usuarios.save(new Usuario(nombre, email, encoder.encode(claveInicial), rol, area, LocalDateTime.now(clock)));
    }
}
