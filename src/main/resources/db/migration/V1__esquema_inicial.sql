-- ============================================================================
-- PQRS - esquema inicial (MySQL 8)
-- Inalterabilidad en el MOTOR (no solo en la app):
--   * pqrs: no se borra; el contenido radicado no se modifica; estados finales no cambian.
--   * pqrs_evento, respuesta, adjunto: solo INSERT (ni UPDATE ni DELETE).
-- Nota: el usuario de la aplicación tampoco tiene permiso DELETE (docker/init/01-usuario-app.sql).
-- ============================================================================

CREATE TABLE area (
  id      BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  nombre  VARCHAR(100) NOT NULL,
  activa  BOOLEAN      NOT NULL DEFAULT TRUE,
  CONSTRAINT uq_area_nombre UNIQUE (nombre)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE usuario (
  id             BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  nombre         VARCHAR(150) NOT NULL,
  email          VARCHAR(150) NOT NULL,
  password_hash  VARCHAR(100) NOT NULL,           -- BCrypt
  rol            VARCHAR(20)  NOT NULL,           -- ADMIN | SUPERVISOR | ANALISTA | RESPONSABLE
  area_id        BIGINT       NULL,
  activo         BOOLEAN      NOT NULL DEFAULT TRUE,
  creado_en      DATETIME(3)  NOT NULL,
  CONSTRAINT uq_usuario_email UNIQUE (email),
  CONSTRAINT fk_usuario_area  FOREIGN KEY (area_id) REFERENCES area (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Un consecutivo por año, incrementado dentro de la transacción (sin duplicados ni saltos).
CREATE TABLE radicado_secuencia (
  anio    INT NOT NULL PRIMARY KEY,
  ultimo  INT NOT NULL
) ENGINE=InnoDB;

CREATE TABLE pqrs (
  id                  BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  -- contenido radicado: INMUTABLE (trigger pqrs_bu)
  radicado            VARCHAR(20)  NOT NULL,
  tipo_original       VARCHAR(20)  NOT NULL,
  nombre_solicitante  VARCHAR(150) NOT NULL,
  email_solicitante   VARCHAR(150) NOT NULL,
  descripcion         TEXT         NOT NULL,
  fecha_radicacion    DATETIME(3)  NOT NULL,
  -- gestión: solo cambia mediante la máquina de estados del servicio
  estado              VARCHAR(20)  NOT NULL,
  validada            BOOLEAN      NOT NULL DEFAULT FALSE,
  tipo_clasificado    VARCHAR(20)  NULL,          -- el analista clasifica; el original se conserva
  prioridad           VARCHAR(10)  NULL,
  area_id             BIGINT       NULL,
  responsable_id      BIGINT       NULL,
  fecha_asignacion    DATETIME(3)  NULL,
  fecha_limite        DATE         NULL,
  CONSTRAINT uq_pqrs_radicado UNIQUE (radicado),
  CONSTRAINT fk_pqrs_area        FOREIGN KEY (area_id)        REFERENCES area (id),
  CONSTRAINT fk_pqrs_responsable FOREIGN KEY (responsable_id) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX ix_pqrs_estado       ON pqrs (estado, validada);
CREATE INDEX ix_pqrs_responsable  ON pqrs (responsable_id, estado);
CREATE INDEX ix_pqrs_fecha_limite ON pqrs (fecha_limite);

-- Historial completo e inmutable (RF-12, RNF-03). usuario_id NULL = ciudadano.
CREATE TABLE pqrs_evento (
  id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  pqrs_id         BIGINT       NOT NULL,
  usuario_id      BIGINT       NULL,
  usuario_nombre  VARCHAR(150) NOT NULL,
  rol             VARCHAR(20)  NOT NULL,          -- ROL interno o CIUDADANO
  accion          VARCHAR(40)  NOT NULL,
  detalle         VARCHAR(1000) NULL,
  creado_en       DATETIME(3)  NOT NULL,
  CONSTRAINT fk_evento_pqrs FOREIGN KEY (pqrs_id) REFERENCES pqrs (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE INDEX ix_evento_pqrs ON pqrs_evento (pqrs_id, creado_en);

-- Respuesta formal al solicitante (también guarda el motivo cuando se rechaza).
CREATE TABLE respuesta (
  id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  pqrs_id       BIGINT       NOT NULL,
  autor_id      BIGINT       NOT NULL,
  autor_nombre  VARCHAR(150) NOT NULL,
  texto         TEXT         NOT NULL,
  creada_en     DATETIME(3)  NOT NULL,
  CONSTRAINT fk_respuesta_pqrs  FOREIGN KEY (pqrs_id)  REFERENCES pqrs (id),
  CONSTRAINT fk_respuesta_autor FOREIGN KEY (autor_id) REFERENCES usuario (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE INDEX ix_respuesta_pqrs ON respuesta (pqrs_id);

-- El archivo vive CIFRADO en disco; aquí solo metadatos (acta: no guardar el binario en la BD).
CREATE TABLE adjunto (
  id               BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
  pqrs_id          BIGINT       NOT NULL,
  nombre_original  VARCHAR(150) NOT NULL,
  tipo_mime        VARCHAR(50)  NOT NULL,         -- detectado por contenido, no el que declara el cliente
  tamano_bytes     BIGINT       NOT NULL,
  nombre_almacen   VARCHAR(80)  NOT NULL,         -- UUID.enc
  sha256           CHAR(64)     NOT NULL,         -- del archivo original (integridad / evidencia)
  creado_en        DATETIME(3)  NOT NULL,
  CONSTRAINT uq_adjunto_almacen UNIQUE (nombre_almacen),
  CONSTRAINT fk_adjunto_pqrs FOREIGN KEY (pqrs_id) REFERENCES pqrs (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE INDEX ix_adjunto_pqrs ON adjunto (pqrs_id);

-- Plazos configurables sin tocar código (RF-17, RNF-13). Días HÁBILES.
CREATE TABLE config_sla (
  id            BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  tipo          VARCHAR(20) NOT NULL,
  prioridad     VARCHAR(10) NOT NULL,
  dias_habiles  INT         NOT NULL,
  CONSTRAINT uq_sla UNIQUE (tipo, prioridad),
  CONSTRAINT ck_sla_dias CHECK (dias_habiles > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE festivo (
  fecha        DATE         NOT NULL PRIMARY KEY,
  descripcion  VARCHAR(100) NOT NULL,
  activo       BOOLEAN      NOT NULL DEFAULT TRUE      -- "quitar" un festivo = desactivarlo (la app no tiene DELETE)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Alertas al supervisor (la generación automática llega en la Fase 3; la tabla ya queda lista).
CREATE TABLE alerta (
  id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
  pqrs_id    BIGINT      NOT NULL,
  tipo       VARCHAR(20) NOT NULL,                -- PROXIMO_A_VENCER | VENCIDA
  creada_en  DATETIME(3) NOT NULL,
  vista      BOOLEAN     NOT NULL DEFAULT FALSE,
  CONSTRAINT uq_alerta UNIQUE (pqrs_id, tipo),    -- una alerta de cada tipo por caso
  CONSTRAINT fk_alerta_pqrs FOREIGN KEY (pqrs_id) REFERENCES pqrs (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ----------------------------------------------------------------------------
-- INALTERABILIDAD EN EL MOTOR
-- ----------------------------------------------------------------------------
CREATE TRIGGER pqrs_bd BEFORE DELETE ON pqrs FOR EACH ROW
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inalterable: una PQRS radicada no se puede eliminar';

CREATE TRIGGER evento_bu BEFORE UPDATE ON pqrs_evento FOR EACH ROW
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inalterable: el historial no se puede modificar';
CREATE TRIGGER evento_bd BEFORE DELETE ON pqrs_evento FOR EACH ROW
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inalterable: el historial no se puede eliminar';

CREATE TRIGGER respuesta_bu BEFORE UPDATE ON respuesta FOR EACH ROW
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inalterable: la respuesta no se puede modificar';
CREATE TRIGGER respuesta_bd BEFORE DELETE ON respuesta FOR EACH ROW
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inalterable: la respuesta no se puede eliminar';

CREATE TRIGGER adjunto_bu BEFORE UPDATE ON adjunto FOR EACH ROW
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inalterable: los adjuntos no se pueden modificar';
CREATE TRIGGER adjunto_bd BEFORE DELETE ON adjunto FOR EACH ROW
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inalterable: los adjuntos no se pueden eliminar';

DELIMITER $$
CREATE TRIGGER pqrs_bu BEFORE UPDATE ON pqrs FOR EACH ROW
BEGIN
  IF NOT (NEW.radicado           <=> OLD.radicado
      AND NEW.tipo_original      <=> OLD.tipo_original
      AND NEW.nombre_solicitante <=> OLD.nombre_solicitante
      AND NEW.email_solicitante  <=> OLD.email_solicitante
      AND NEW.descripcion        <=> OLD.descripcion
      AND NEW.fecha_radicacion   <=> OLD.fecha_radicacion) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inalterable: el contenido radicado no se puede modificar';
  END IF;
  IF OLD.estado IN ('CERRADA', 'RECHAZADA') AND NOT (NEW.estado <=> OLD.estado) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inalterable: una PQRS en estado final no cambia de estado';
  END IF;
  IF OLD.validada = TRUE AND NEW.validada = FALSE THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Inalterable: una validación no se revierte';
  END IF;
END$$
DELIMITER ;

-- ----------------------------------------------------------------------------
-- DATOS DE PARTIDA (editables luego desde el panel de administración)
-- ----------------------------------------------------------------------------
INSERT INTO area (nombre) VALUES ('Atención al Cliente'), ('Facturación'), ('Soporte Técnico');

-- Valores del prototipo anterior (Alta 5 / Media 10 / Baja 15). CONFIRMAR con el cliente los plazos
-- legales e internos por tipo; basta con actualizar esta tabla, no hace falta tocar código.
INSERT INTO config_sla (tipo, prioridad, dias_habiles) VALUES
  ('PETICION','ALTA',5),   ('PETICION','MEDIA',10),   ('PETICION','BAJA',15),
  ('QUEJA','ALTA',5),      ('QUEJA','MEDIA',10),      ('QUEJA','BAJA',15),
  ('RECLAMO','ALTA',5),    ('RECLAMO','MEDIA',10),    ('RECLAMO','BAJA',15),
  ('SUGERENCIA','ALTA',5), ('SUGERENCIA','MEDIA',10), ('SUGERENCIA','BAJA',15);

-- festivo: queda VACÍA a propósito. Cárguela con el calendario oficial vigente;
-- mientras esté vacía, los plazos solo excluyen sábados y domingos.
