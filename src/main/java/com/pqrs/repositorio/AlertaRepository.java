package com.pqrs.repositorio;

import com.pqrs.dominio.TipoAlerta;
import com.pqrs.modelo.Alerta;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlertaRepository extends JpaRepository<Alerta, Long> {
    boolean existsByPqrsIdAndTipo(Long pqrsId, TipoAlerta tipo);

    List<Alerta> findAllByOrderByVistaAscCreadaEnDesc();

    long countByVistaFalse();
}
