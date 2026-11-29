#!/bin/bash
# Prueba REAL de la inalterabilidad contra su MySQL: intenta alterar/borrar con el usuario de la aplicación
# y comprueba que el motor lo impide (triggers + falta de permiso DELETE), y que lo legítimo sí funciona.
#
# ATENCIÓN: VACÍA las tablas de la base. Úsela SOLO en una base de desarrollo, después de aplicar la migración V1.
#   CONFIRMAR=si ROOT_CMD="mysql -h127.0.0.1 -uroot -proot_dev" ./scripts/probar-triggers.sh
set -u
[ "${CONFIRMAR:-}" = "si" ] || { echo "Esto vacía las tablas de la base 'pqrs'. Ejecute con CONFIRMAR=si (solo en desarrollo)."; exit 2; }
ROOT_CMD="${ROOT_CMD:-mysql -uroot}"
HOST_ARGS="${HOST_ARGS:-}"
APP="mysql $HOST_ARGS -upqrs_app -p${APP_PASS:-pqrs_app_dev} pqrs -N -s"
ok=0; bad=0
# espera error (esperado) o éxito según el caso
esperar_error() { local desc="$1"; shift; out=$($APP -e "$1" 2>&1); if echo "$out" | grep -q "ERROR"; then echo "  OK   bloqueado: $desc  -> $(echo "$out" | sed 's/.*ERROR [0-9]* ([0-9A-Z]*) at line [0-9]*: //' | head -1)"; ok=$((ok+1)); else echo "  FALLA NO bloqueado: $desc"; bad=$((bad+1)); fi; }
esperar_exito() { local desc="$1"; shift; out=$($APP -e "$1" 2>&1); if echo "$out" | grep -q "ERROR"; then echo "  FALLA debía permitirse: $desc -> $out"; bad=$((bad+1)); else echo "  OK   permitido: $desc"; ok=$((ok+1)); fi; }

$ROOT_CMD pqrs -e "DELETE FROM alerta; SET FOREIGN_KEY_CHECKS=0; TRUNCATE pqrs_evento; TRUNCATE respuesta; TRUNCATE adjunto; TRUNCATE pqrs; TRUNCATE usuario; SET FOREIGN_KEY_CHECKS=1;" 2>&1 | grep -v Warning

esperar_exito "crear usuario" "INSERT INTO usuario (nombre,email,password_hash,rol,area_id,activo,creado_en) VALUES ('María','m@x.com','hash','RESPONSABLE',1,TRUE,NOW(3));"
esperar_exito "radicar PQRS" "INSERT INTO pqrs (radicado,tipo_original,nombre_solicitante,email_solicitante,descripcion,fecha_radicacion,estado,validada) VALUES ('PQRS-2026-000001','QUEJA','Juan','j@x.com','Descripción larga de prueba',NOW(3),'RADICADA',FALSE);"
esperar_exito "registrar evento" "INSERT INTO pqrs_evento (pqrs_id,usuario_nombre,rol,accion,detalle,creado_en) VALUES (1,'Juan','CIUDADANO','RADICADA','x',NOW(3));"
esperar_exito "gestión: validar y asignar (UPDATE de campos de gestión)" "UPDATE pqrs SET validada=TRUE, tipo_clasificado='QUEJA', prioridad='ALTA', area_id=1, responsable_id=1, estado='ASIGNADA', fecha_limite='2026-12-01' WHERE id=1;"
esperar_exito "insertar respuesta" "INSERT INTO respuesta (pqrs_id,autor_id,autor_nombre,texto,creada_en) VALUES (1,1,'María','Respuesta formal',NOW(3));"
echo "--- ataques ---"
esperar_error "cambiar la descripción radicada" "UPDATE pqrs SET descripcion='alterada' WHERE id=1;"
esperar_error "cambiar el solicitante" "UPDATE pqrs SET nombre_solicitante='Otro' WHERE id=1;"
esperar_error "cambiar el radicado" "UPDATE pqrs SET radicado='PQRS-2026-999999' WHERE id=1;"
esperar_error "cambiar la fecha de radicación" "UPDATE pqrs SET fecha_radicacion='2020-01-01' WHERE id=1;"
esperar_error "cambiar el tipo original" "UPDATE pqrs SET tipo_original='PETICION' WHERE id=1;"
esperar_error "revertir la validación" "UPDATE pqrs SET validada=FALSE WHERE id=1;"
esperar_error "borrar la PQRS" "DELETE FROM pqrs WHERE id=1;"
esperar_error "editar un evento del historial" "UPDATE pqrs_evento SET detalle='falsificado' WHERE id=1;"
esperar_error "borrar un evento del historial" "DELETE FROM pqrs_evento WHERE id=1;"
esperar_error "editar la respuesta" "UPDATE respuesta SET texto='cambiada' WHERE id=1;"
esperar_error "borrar la respuesta" "DELETE FROM respuesta WHERE id=1;"
esperar_error "borrar un usuario (sin permiso DELETE)" "DELETE FROM usuario WHERE id=1;"
esperar_error "borrar festivos/áreas (sin permiso DELETE)" "DELETE FROM area WHERE id=1;"
echo "--- estados finales ---"
esperar_exito "cerrar el caso (ASIGNADA→CERRADA a nivel BD)" "UPDATE pqrs SET estado='CERRADA' WHERE id=1;"
esperar_error "mover un caso CERRADO a otro estado" "UPDATE pqrs SET estado='RADICADA' WHERE id=1;"
esperar_exito "mismo estado final (sin cambio) no estorba" "UPDATE pqrs SET estado='CERRADA' WHERE id=1;"
echo "--- alertas ---"
esperar_exito "alerta nueva" "INSERT INTO alerta (pqrs_id,tipo,creada_en,vista) VALUES (1,'VENCIDA',NOW(3),FALSE);"
esperar_error "alerta duplicada (caso+tipo)" "INSERT INTO alerta (pqrs_id,tipo,creada_en,vista) VALUES (1,'VENCIDA',NOW(3),FALSE);"
esperar_exito "marcar alerta vista" "UPDATE alerta SET vista=TRUE WHERE id=1;"
echo; echo "RESULTADO: $ok correctos, $bad con problema"
