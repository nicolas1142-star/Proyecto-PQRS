package com.pqrs.modelo;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import org.hibernate.annotations.Immutable;

/** Respuesta formal al solicitante. Solo INSERT: una vez registrada no se edita ni se borra. */
@Entity
@Immutable
@Table(name = "respuesta")
public class Respuesta {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pqrs_id", nullable = false)
    private Long pqrsId;

    @Column(name = "autor_id", nullable = false)
    private Long autorId;

    @Column(name = "autor_nombre", nullable = false, length = 150)
    private String autorNombre;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String texto;

    @Column(name = "creada_en", nullable = false)
    private LocalDateTime creadaEn;

    protected Respuesta() {}

    public Respuesta(Long pqrsId, Long autorId, String autorNombre, String texto, LocalDateTime creadaEn) {
        this.pqrsId = pqrsId;
        this.autorId = autorId;
        this.autorNombre = autorNombre;
        this.texto = texto;
        this.creadaEn = creadaEn;
    }

    public Long getId() { return id; }
    public Long getPqrsId() { return pqrsId; }
    public String getTexto() { return texto; }
    public LocalDateTime getCreadaEn() { return creadaEn; }
}
