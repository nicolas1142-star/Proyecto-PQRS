package com.pqrs.repositorio;

import com.pqrs.dominio.Estado;
import com.pqrs.modelo.Pqrs;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PqrsRepository extends JpaRepository<Pqrs, Long> {
    Optional<Pqrs> findByRadicado(String radicado);

    /** El filtro de propiedad va en la CONSULTA: un responsable no puede ni saber que otro caso existe. */
    Optional<Pqrs> findByRadicadoAndResponsable_Id(String radicado, Long responsableId);

    List<Pqrs> findByResponsable_IdOrderByFechaLimiteAsc(Long responsableId);

    List<Pqrs> findByEstadoAndValidadaFalseOrderByFechaRadicacionAsc(Estado estado);

    List<Pqrs> findByEstadoOrderByFechaRadicacionDesc(Estado estado);

    List<Pqrs> findAllByOrderByFechaRadicacionDesc();

    List<Pqrs> findByEstadoIn(java.util.Collection<Estado> estados);
}
