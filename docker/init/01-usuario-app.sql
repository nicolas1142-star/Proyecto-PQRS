-- Usuario con el que corre la APLICACIÓN. Nunca tiene DELETE (inalterabilidad a nivel de motor).
-- Los triggers de la migración V1 bloquean además los UPDATE sobre las tablas de historial.
-- Las migraciones las ejecuta otro usuario (root en desarrollo) vía spring.flyway.user.
CREATE USER IF NOT EXISTS 'pqrs_app'@'%' IDENTIFIED BY 'pqrs_app_dev';
GRANT SELECT, INSERT, UPDATE ON pqrs.* TO 'pqrs_app'@'%';
FLUSH PRIVILEGES;

-- Usuario SOLO LECTURA para los respaldos (scripts/respaldo.sh). Puede leer tablas y triggers, nada más.
CREATE USER IF NOT EXISTS 'pqrs_backup'@'%' IDENTIFIED BY 'pqrs_backup_dev';
GRANT SELECT, SHOW VIEW, TRIGGER ON pqrs.* TO 'pqrs_backup'@'%';
FLUSH PRIVILEGES;
