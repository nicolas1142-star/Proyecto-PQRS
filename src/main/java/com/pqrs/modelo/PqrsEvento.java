package com.pqrs.modelo;

import com.pqrs.dominio.Actor;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import org.hibernate.annotations.Immutable;

/** Historial inmutable: solo INSERT (también lo impide MySQL con triggers). */
@Entity
@Immutable
@Table(name = "pqrs_evento")
public class PqrsEvento {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pqrs_id", nullable = false)
    private Long pqrsId;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "usuario_nombre", nullable = false, length = 150)
    private String usuarioNombre;

    @Column(nullable = false, length = 20)
    private String rol;

    @Column(nullable = false, length = 40)
    private String accion;

    @Column(length = 1000)
    private String detalle;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    protected PqrsEvento() {}

    private PqrsEvento(Long pqrsId, Long usuarioId, String usuarioNombre, String rol, String accion, String detalle, LocalDateTime creadoEn) {
        this.pqrsId = pqrsId;
        this.usuarioId = usuarioId;
        this.usuarioNombre = usuarioNombre;
        this.rol = rol;
        this.accion = accion;
        this.detalle = detalle != null && detalle.length() > 1000 ? detalle.substring(0, 1000) : detalle;
        this.creadoEn = creadoEn;
    }

    /** Acción del ciudadano (no tiene usuario interno). */
    public static PqrsEvento ciudadano(Long pqrsId, String nombre, String accion, String detalle, LocalDateTime ahora) {
        return new PqrsEvento(pqrsId, null, nombre, "CIUDADANO", accion, detalle, ahora);
    }

    public static PqrsEvento de(Long pqrsId, Actor actor, String accion, String detalle, LocalDateTime ahora) {
        return new PqrsEvento(pqrsId, actor.id(), actor.nombre(), actor.rol().name(), accion, detalle, ahora);
    }

    public Long getPqrsId() { return pqrsId; }
    public String getUsuarioNombre() { return usuarioNombre; }
    public String getRol() { return rol; }
    public String getAccion() { return accion; }
    public String getDetalle() { return detalle; }
    public LocalDateTime getCreadoEn() { return creadoEn; }
}
