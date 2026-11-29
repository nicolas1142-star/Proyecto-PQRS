package com.pqrs.modelo;

import jakarta.persistence.*;

@Entity
@Table(name = "area")
public class Area {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nombre;

    @Column(nullable = false)
    private boolean activa = true;

    protected Area() {}
    public Area(String nombre) { this.nombre = nombre; }

    public void actualizar(String nombre, boolean activa) {
        this.nombre = nombre;
        this.activa = activa;
    }

    public Long getId() { return id; }
    public String getNombre() { return nombre; }
    public boolean isActiva() { return activa; }
}
