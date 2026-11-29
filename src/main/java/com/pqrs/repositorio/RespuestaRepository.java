package com.pqrs.repositorio;

import com.pqrs.modelo.Respuesta;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RespuestaRepository extends JpaRepository<Respuesta, Long> {
    Optional<Respuesta> findFirstByPqrsIdOrderByIdDesc(Long pqrsId);

    boolean existsByPqrsId(Long pqrsId);
}
