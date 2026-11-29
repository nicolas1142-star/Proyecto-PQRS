package com.pqrs.repositorio;

import com.pqrs.modelo.Festivo;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FestivoRepository extends JpaRepository<Festivo, LocalDate> {
}
