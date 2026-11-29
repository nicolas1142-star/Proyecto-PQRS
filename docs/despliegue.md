# Despliegue, HTTPS y copias de seguridad

## Variables de entorno (producción)
| Variable | Para qué |
|---|---|
| `SPRING_PROFILES_ACTIVE=prod` | Evita el perfil `dev` (que trae claves de desarrollo) |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Base de datos con el usuario de la **aplicación** (sin `DELETE`) |
| `DB_MIGRACION_USER`, `DB_MIGRACION_PASSWORD` | Usuario con permisos DDL, solo para Flyway |
| `PQRS_CLAVE_ADJUNTOS` | Clave AES-256 en base64: `openssl rand -base64 32` |
| `PQRS_ADJUNTOS_DIR` | Carpeta de adjuntos cifrados (fuera de la carpeta pública) |
| `PQRS_CLAVE_INICIAL` | Clave con la que se crean los usuarios de partida (cámbiela al primer ingreso) |
| `PQRS_COOKIE_SECURE=true` | La cookie de sesión solo viaja por HTTPS |

> **Guarde `PQRS_CLAVE_ADJUNTOS` aparte y con respaldo.** Si se pierde, los adjuntos no se pueden descifrar. Si se cambia, los anteriores quedan ilegibles.

## HTTPS (RNF-02)
La aplicación habla HTTP en el puerto 8080; HTTPS se termina en un proxy inverso. Ejemplo con Caddy (obtiene y renueva el certificado solo):
```
pqrs.midominio.gov.co {
    reverse_proxy localhost:8080
}
```
Con proxy, agregue `server.forward-headers-strategy=framework` para que el límite de intentos use la IP real del visitante.

## Usuarios de base de datos
- `pqrs_app`: `SELECT, INSERT, UPDATE` (sin `DELETE`). Es el que usa la aplicación.
- `pqrs_backup`: `SELECT, SHOW VIEW, TRIGGER` (solo lectura). Es el que usa el respaldo.
- Cambie las claves de desarrollo de `docker/init/01-usuario-app.sql` antes de producción.

## Copias de seguridad (RNF-11)
```bash
# todos los días a las 2:00
0 2 * * *  DB_PASSWORD='...' PQRS_ADJUNTOS_DIR=/var/pqrs/adjuntos DESTINO=/var/respaldos/pqrs /opt/pqrs/scripts/respaldo.sh
```
El script respalda la base **con sus triggers** y la carpeta de adjuntos, valida el archivo y borra los que superen `DIAS_RETENCION` (14 por defecto). Los archivos quedan con permisos `600`. Copie periódicamente `DESTINO` a **otra máquina**: un respaldo en el mismo disco no protege de un fallo del disco.

### Restaurar
```bash
mysql -uroot -e "CREATE DATABASE pqrs CHARACTER SET utf8mb4;"
gunzip -c pqrs-db-AAAAMMDD-HHMMSS.sql.gz | mysql -uroot pqrs
tar -xzf pqrs-adjuntos-AAAAMMDD-HHMMSS.tar.gz -C /var/pqrs/adjuntos
```
Pruebe la restauración en una base aparte **antes** de necesitarla.

## Límites conocidos (una sola instancia)
Las sesiones, el límite de intentos y los reportes viven en memoria. Para varias instancias hay que mover las sesiones a Redis/BD (Spring Session), el límite de intentos al proxy, y los reportes a consultas SQL agregadas.
