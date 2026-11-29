package com.pqrs.modelo;

import com.pqrs.dominio.TipoAlerta;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Alerta para el supervisor. Una por (caso, tipo): la restricción UNIQUE evita duplicados. */
@Entity
@Table(name = "alerta")
public class Alerta {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pqrs_id", nullable = false, updatable = false)
    private Long pqrsId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private TipoAlerta tipo;

    @Column(name = "creada_en", nullable = false, updatable = false)
    private LocalDateTime creadaEn;

    @Column(nullable = false)
    private boolean vista;

    protected Alerta() {}

    public Alerta(Long pqrsId, TipoAlerta tipo, LocalDateTime creadaEn) {
        this.pqrsId = pqrsId;
        this.tipo = tipo;
        this.creadaEn = creadaEn;
    }

    public void marcarVista() { this.vista = true; }

    public Long getId() { return id; }
    public Long getPqrsId() { return pqrsId; }
    public TipoAlerta getTipo() { return tipo; }
    public LocalDateTime getCreadaEn() { return creadaEn; }
    public boolean isVista() { return vista; }
}
