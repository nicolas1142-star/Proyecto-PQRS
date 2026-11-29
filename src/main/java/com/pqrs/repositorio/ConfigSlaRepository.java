package com.pqrs.repositorio;

import com.pqrs.dominio.Prioridad;
import com.pqrs.dominio.TipoPqrs;
import com.pqrs.modelo.ConfigSla;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConfigSlaRepository extends JpaRepository<ConfigSla, Long> {
    Optional<ConfigSla> findByTipoAndPrioridad(TipoPqrs tipo, Prioridad prioridad);
}
