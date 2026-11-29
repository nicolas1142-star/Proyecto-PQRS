#!/bin/bash
# Prueba de concurrencia del consecutivo de radicado: 20 sesiones x 10 radicaciones simultáneas con EXACTAMENTE
# el SQL de SecuenciaRadicado. Debe dar 200 números únicos, de 1 a 200, sin errores.
# (La versión anterior, INSERT IGNORE + UPDATE, producía deadlocks 1213: no volver a ese patrón.)
#
# ATENCIÓN: borra la tabla radicado_secuencia. Solo en desarrollo.
#   CONFIRMAR=si ROOT_CMD="mysql -h127.0.0.1 -uroot -proot_dev" HOST_ARGS="-h127.0.0.1" ./scripts/probar-radicado-concurrente.sh
set -u
[ "${CONFIRMAR:-}" = "si" ] || { echo "Esto borra radicado_secuencia. Ejecute con CONFIRMAR=si (solo en desarrollo)."; exit 2; }
ROOT_CMD="${ROOT_CMD:-mysql -uroot}"; HOST_ARGS="${HOST_ARGS:-}"; PASS="${APP_PASS:-pqrs_app_dev}"
OUT="$(mktemp)"
$ROOT_CMD pqrs -e "DELETE FROM radicado_secuencia" 2>/dev/null
trabajador() {
  for i in $(seq 1 10); do
    mysql $HOST_ARGS -upqrs_app -p"$PASS" pqrs -N -s 2>&1 <<SQL | grep -v Warning
START TRANSACTION;
INSERT INTO radicado_secuencia (anio, ultimo) VALUES (2026, 1) ON DUPLICATE KEY UPDATE ultimo = ultimo + 1;
SELECT ultimo FROM radicado_secuencia WHERE anio = 2026;
COMMIT;
SQL
  done
}
for w in $(seq 1 20); do trabajador >> "$OUT" & done; wait
total=$(grep -c '^[0-9]*$' "$OUT"); unicos=$(grep '^[0-9]*$' "$OUT" | sort -n | uniq | wc -l)
min=$(grep '^[0-9]*$' "$OUT" | sort -n | head -1); max=$(grep '^[0-9]*$' "$OUT" | sort -n | tail -1); errs=$(grep -c ERROR "$OUT")
echo "entregados=$total únicos=$unicos rango=$min..$max errores=$errs"
rm -f "$OUT"
[ "$total" = 200 ] && [ "$unicos" = 200 ] && [ "$min" = 1 ] && [ "$max" = 200 ] && [ "$errs" = 0 ] \
  && echo "OK: consecutivo correcto bajo concurrencia" || { echo "PROBLEMA en el consecutivo"; exit 1; }
