package com.pqrs.repositorio;

import com.pqrs.dominio.Rol;
import com.pqrs.modelo.Usuario;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByEmail(String email);

    boolean existsByEmail(String email);

    List<Usuario> findAllByOrderByNombreAsc();

    List<Usuario> findByRolAndActivoTrue(Rol rol);

    List<Usuario> findByRolAndActivoTrueAndArea_Id(Rol rol, Long areaId);
}
