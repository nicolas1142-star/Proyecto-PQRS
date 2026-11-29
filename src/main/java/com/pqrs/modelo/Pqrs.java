package com.pqrs.modelo;

import com.pqrs.dominio.Estado;
import com.pqrs.dominio.Prioridad;
import com.pqrs.dominio.TipoPqrs;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Una PQRS radicada. El CONTENIDO (radicado, tipo original, solicitante, descripción, fecha) es
 * inmutable: updatable=false aquí y trigger pqrs_bu en MySQL. La gestión (estado, asignación) solo
 * cambia a través de los métodos de abajo, que a su vez solo llama GestionServicio después de
 * pasar por MaquinaEstados.
 */
@Entity
@Table(name = "pqrs")
public class Pqrs {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // ---- contenido radicado (INMUTABLE) ----
    @Column(nullable = false, updatable = false, length = 20)
    private String radicado;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_original", nullable = false, updatable = false, length = 20)
    private TipoPqrs tipoOriginal;

    @Column(name = "nombre_solicitante", nullable = false, updatable = false, length = 150)
    private String nombreSolicitante;

    @Column(name = "email_solicitante", nullable = false, updatable = false, length = 150)
    private String emailSolicitante;

    @Column(nullable = false, updatable = false, columnDefinition = "TEXT")
    private String descripcion;

    @Column(name = "fecha_radicacion", nullable = false, updatable = false)
    private LocalDateTime fechaRadicacion;

    // ---- gestión ----
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Estado estado;

    @Column(nullable = false)
    private boolean validada;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_clasificado", length = 20)
    private TipoPqrs tipoClasificado;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private Prioridad prioridad;

    @ManyToOne
    @JoinColumn(name = "area_id")
    private Area area;

    @ManyToOne
    @JoinColumn(name = "responsable_id")
    private Usuario responsable;

    @Column(name = "fecha_asignacion")
    private LocalDateTime fechaAsignacion;

    @Column(name = "fecha_limite")
    private LocalDate fechaLimite;

    protected Pqrs() {}

    public Pqrs(String radicado, TipoPqrs tipoOriginal, String nombre, String email, String descripcion, LocalDateTime fechaRadicacion) {
        this.radicado = radicado;
        this.tipoOriginal = tipoOriginal;
        this.nombreSolicitante = nombre;
        this.emailSolicitante = email;
        this.descripcion = descripcion;
        this.fechaRadicacion = fechaRadicacion;
        this.estado = Estado.RADICADA;
        this.validada = false;
    }

    /** El analista valida y clasifica; el tipo original se conserva. El estado NO cambia aquí. */
    public void marcarValidada(TipoPqrs clasificado) {
        this.validada = true;
        this.tipoClasificado = clasificado;
    }

    public void asignar(Area area, Usuario responsable, Prioridad prioridad, LocalDateTime fechaAsignacion, LocalDate fechaLimite) {
        this.area = area;
        this.responsable = responsable;
        this.prioridad = prioridad;
        this.fechaAsignacion = fechaAsignacion;
        this.fechaLimite = fechaLimite;
        // Solo la PRIMERA asignación mueve el estado; reasignar un caso En Gestión no lo regresa a Asignada.
        if (this.estado == Estado.RADICADA) this.estado = Estado.ASIGNADA;
    }

    /** Un responsable pasa el caso a un compañero de su misma área: no cambia área, prioridad, plazo ni estado. */
    public void reasignarResponsable(Usuario nuevo) { this.responsable = nuevo; }

    /** Solo debe llamarse después de MaquinaEstados.validar(...). */
    public void aplicarEstado(Estado nuevo) { this.estado = nuevo; }

    public Long getId() { return id; }
    public String getRadicado() { return radicado; }
    public TipoPqrs getTipoOriginal() { return tipoOriginal; }
    public String getNombreSolicitante() { return nombreSolicitante; }
    public String getEmailSolicitante() { return emailSolicitante; }
    public String getDescripcion() { return descripcion; }
    public LocalDateTime getFechaRadicacion() { return fechaRadicacion; }
    public Estado getEstado() { return estado; }
    public boolean isValidada() { return validada; }
    public TipoPqrs getTipoClasificado() { return tipoClasificado; }
    public Prioridad getPrioridad() { return prioridad; }
    public Area getArea() { return area; }
    public Usuario getResponsable() { return responsable; }
    public LocalDateTime getFechaAsignacion() { return fechaAsignacion; }
    public LocalDate getFechaLimite() { return fechaLimite; }
}
