package com.pqrs.repositorio;

import com.pqrs.modelo.Area;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AreaRepository extends JpaRepository<Area, Long> {
    List<Area> findByActivaTrueOrderByNombreAsc();

    Optional<Area> findByNombre(String nombre);

    List<Area> findAllByOrderByNombreAsc();
}
