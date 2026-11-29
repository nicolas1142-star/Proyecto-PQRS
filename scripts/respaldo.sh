#!/usr/bin/env bash
# Respaldo de la base de datos (con triggers) y de los adjuntos cifrados.  RNF-11.
#
# Uso (programar con cron, p. ej. todos los días a las 2:00):
#   0 2 * * *  DB_PASSWORD='...' PQRS_ADJUNTOS_DIR=/var/pqrs/adjuntos DESTINO=/var/respaldos/pqrs /opt/pqrs/scripts/respaldo.sh
#
# Variables (todas opcionales, con valores de desarrollo):
#   DB_HOST DB_PORT DB_NAME DB_USER DB_PASSWORD   usuario de RESPALDO (solo lectura), ver docker/init/01-usuario-app.sql
#   PQRS_ADJUNTOS_DIR   carpeta de adjuntos cifrados
#   DESTINO             carpeta donde se guardan los respaldos
#   DIAS_RETENCION      respaldos más antiguos que esto se borran (por defecto 14)
#
# IMPORTANTE: los adjuntos están cifrados. Guarde la clave (PQRS_CLAVE_ADJUNTOS) en un lugar SEPARADO y seguro:
# sin ella, el respaldo de los adjuntos no se puede descifrar.
set -euo pipefail

DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_NAME="${DB_NAME:-pqrs}"
DB_USER="${DB_USER:-pqrs_backup}"
export MYSQL_PWD="${DB_PASSWORD:-pqrs_backup_dev}"          # evita poner la clave en la línea de comandos
ADJUNTOS_DIR="${PQRS_ADJUNTOS_DIR:-./data/adjuntos}"
DESTINO="${DESTINO:-./respaldos}"
DIAS_RETENCION="${DIAS_RETENCION:-14}"

sello="$(date +%Y%m%d-%H%M%S)"
mkdir -p "$DESTINO"
umask 077                                                      # solo el dueño puede leer los respaldos

sql="$DESTINO/pqrs-db-$sello.sql.gz"
mysqldump -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER" \
  --single-transaction --routines --triggers --no-tablespaces --default-character-set=utf8mb4 \
  "$DB_NAME" | gzip -9 > "$sql"
gzip -t "$sql"                                                 # comprueba que el archivo no quedó corrupto
echo "Base de datos respaldada: $sql ($(du -h "$sql" | cut -f1))"

if [ -d "$ADJUNTOS_DIR" ]; then
  tar_adj="$DESTINO/pqrs-adjuntos-$sello.tar.gz"
  tar -czf "$tar_adj" -C "$ADJUNTOS_DIR" .
  echo "Adjuntos respaldados:   $tar_adj ($(du -h "$tar_adj" | cut -f1))"
else
  echo "AVISO: no existe la carpeta de adjuntos ($ADJUNTOS_DIR); solo se respaldó la base de datos." >&2
fi

# Retención: borra respaldos viejos
find "$DESTINO" -maxdepth 1 -type f \( -name 'pqrs-db-*.sql.gz' -o -name 'pqrs-adjuntos-*.tar.gz' \) -mtime "+$DIAS_RETENCION" -print -delete \
  | sed 's/^/Eliminado por antigüedad: /' || true
echo "Listo. Para restaurar: ver docs/despliegue.md"
