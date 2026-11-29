package com.pqrs.modelo;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "festivo")
public class Festivo {
    @Id
    private LocalDate fecha;

    @Column(nullable = false, length = 100)
    private String descripcion;

    @Column(nullable = false)
    private boolean activo = true;

    protected Festivo() {}

    public Festivo(LocalDate fecha, String descripcion) {
        this.fecha = fecha;
        this.descripcion = descripcion;
    }

    public void actualizar(String descripcion, boolean activo) {
        this.descripcion = descripcion;
        this.activo = activo;
    }

    public LocalDate getFecha() { return fecha; }
    public String getDescripcion() { return descripcion; }
    public boolean isActivo() { return activo; }
}
