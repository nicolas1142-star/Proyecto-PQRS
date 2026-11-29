package com.pqrs.repositorio;

import com.pqrs.modelo.Adjunto;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdjuntoRepository extends JpaRepository<Adjunto, Long> {
    List<Adjunto> findByPqrsId(Long pqrsId);

    long countByPqrsId(Long pqrsId);
}
