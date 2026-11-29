package com.pqrs.repositorio;

import com.pqrs.modelo.PqrsEvento;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventoRepository extends JpaRepository<PqrsEvento, Long> {
    List<PqrsEvento> findByPqrsIdOrderByCreadoEnAscIdAsc(Long pqrsId);
}
