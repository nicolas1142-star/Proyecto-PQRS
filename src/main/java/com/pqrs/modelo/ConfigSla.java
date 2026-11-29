package com.pqrs.modelo;

import com.pqrs.dominio.Prioridad;
import com.pqrs.dominio.TipoPqrs;
import jakarta.persistence.*;

/** Plazo en días hábiles por tipo y prioridad. Configurable desde BD (RF-17). */
@Entity
@Table(name = "config_sla")
public class ConfigSla {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoPqrs tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Prioridad prioridad;

    @Column(name = "dias_habiles", nullable = false)
    private int diasHabiles;

    protected ConfigSla() {}

    public Long getId() { return id; }
    public void setDiasHabiles(int diasHabiles) { this.diasHabiles = diasHabiles; }
    public TipoPqrs getTipo() { return tipo; }
    public Prioridad getPrioridad() { return prioridad; }
    public int getDiasHabiles() { return diasHabiles; }
}
