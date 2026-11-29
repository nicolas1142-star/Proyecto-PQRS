# Cómo arrancar y qué hacer si algo falla

> La capa Spring de este proyecto **nunca se ha ejecutado**; es esperable que la primera vez aparezca algún fallo.
> Esta guía lista los más probables. Si el suyo no está, envíe lo que se pide en la última sección.

## 0. Antes de empezar (2 minutos)
```bash
java -version      # debe decir 17 o superior
mvn -v             # Maven 3.9+ (o use el Maven de IntelliJ / VS Code)
docker --version   # Docker Desktop abierto y en ejecución
node --version     # 20 o superior (solo para la prueba de humo)
```
Los puertos **3306** (MySQL) y **8080** (la aplicación) deben estar libres.

## 1. Orden de arranque y qué debería ver
| Paso | Comando | Debe ver |
|---|---|---|
| 1 | `docker compose up -d` | `Container pqrs-mysql Started` |
| 2 | `docker compose logs mysql` | `ready for connections` (dos veces; la primera arranque tarda ~30 s) |
| 3 | `mvn spring-boot:run` | `Migrating schema ... to version "1"` · `Successfully applied 1 migration` · `Usuarios iniciales creados` · `Started PqrsApplication` |
| 4 | Navegador → http://localhost:8080 | La página "Peticiones, Quejas, Reclamos y Sugerencias" |
| 5 | `node scripts/prueba-humo.mjs` | `✔ El flujo completo funciona de punta a punta.` |

Sin Java ni Docker puede **ver las pantallas** con datos simulados: `node scripts/servidor-simulado.mjs` (no es el backend real).

## 2. Fallos al compilar o descargar dependencias
| Síntoma | Causa probable y solución |
|---|---|
| `Non-resolvable parent POM` / `Could not transfer artifact` | Sin internet o detrás de un proxy: configure `~/.m2/settings.xml`. Compruebe que existe Spring Boot **4.1.2** (https://spring.io/projects/spring-boot) |
| `Could not find artifact ...spring-boot-starter-webmvc` | Cambie en `pom.xml` por `spring-boot-starter-web` |
| Flyway no se ejecuta (no aparece `Migrating schema`) | En Spring Boot 4 hace falta `spring-boot-starter-flyway` (ya está en el `pom.xml`); verifique que no lo borró |
| `release version 17 not supported` / `invalid target release` | Su JDK es menor que 17 |
| `cannot find symbol` en clases de `org.springframework.security` o `jakarta.persistence` | Probable cambio de nombre en Spring Boot 4. **Envíeme las primeras 20 líneas del error.** Candidatos: `new DaoAuthenticationProvider(detalles)` (en versiones antiguas: constructor vacío + `setUserDetailsService`), `HttpStatusEntryPoint`, `org.hibernate.annotations.Immutable` |

## 3. Fallos al arrancar la aplicación
| Síntoma en el log | Causa y solución |
|---|---|
| `Communications link failure` / `Connection refused` | MySQL aún no está listo (espere y reintente) o el contenedor cayó: `docker compose ps` y `docker compose logs mysql` |
| `Access denied for user 'root'` (Flyway) | La contraseña no coincide con `root_dev`. Un volumen viejo conserva la clave anterior: `docker compose down -v` y vuelva a subir |
| `Access denied for user 'pqrs_app'` | Los scripts de `docker/init` solo corren al **crear** el volumen. Si lo creó antes: `docker compose down -v && docker compose up -d` |
| `You do not have the SUPER privilege and binary logging is enabled` (al crear triggers) | Ejecute la migración como `root` (ya lo hace en desarrollo) o active `log_bin_trust_function_creators=1` en MySQL |
| `Migration ... failed` / `Detected failed migration` | En **desarrollo**: `docker compose down -v` y reintente. En producción nunca edite una migración ya aplicada |
| `Falta la clave de cifrado de adjuntos` | No cargó el perfil `dev` (revise `SPRING_PROFILES_ACTIVE`) o falta `PQRS_CLAVE_ADJUNTOS` |
| `Port 8080 was already in use` | `mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8081` y use `BASE_URL=http://localhost:8081` en la prueba |
| `Table 'pqrs.xxx' doesn't exist` / `Unknown column` | Desajuste entre una entidad y el SQL: **envíeme el mensaje completo** |
| `UnsatisfiedDependencyException` / `circular dependency` | **Envíeme el mensaje completo** (primeras 30 líneas del `Caused by`) |

Para empezar de cero en desarrollo: `docker compose down -v` y borre la carpeta `data/adjuntos`.

## 4. Fallos con la aplicación arrancada (la prueba de humo falla)
| Síntoma | Causa y solución |
|---|---|
| La prueba responde `No se pudo conectar` | La aplicación no está en `BASE_URL` (por defecto `http://localhost:8080`) |
| Todas las rutas de `/api/**` devuelven `401` incluso después de iniciar sesión | La cookie no se guarda: no use `PQRS_COOKIE_SECURE=true` con `http://` (solo con HTTPS) |
| Todos los `POST` internos devuelven `403` | CSRF quedó activo: revise que `SeguridadConfig` tenga `csrf.disable()` |
| Las fechas llegan como `[2026,11,23,...]` y la pantalla muestra "Invalid Date" | Agregue a `application.properties`: `spring.jackson.serialization.write-dates-as-timestamps=false` (en Spring Boot 4 normalmente ya viene así) |
| Radicar devuelve `500` | Mire el log de la aplicación: casi siempre es una columna o tabla que no coincide, o la carpeta de adjuntos sin permisos |
| Descargar un adjunto da `500` con "No se pudo descifrar" | Se cambió `PQRS_CLAVE_ADJUNTOS` después de subir archivos, o `data/adjuntos` es de otra clave. En desarrollo: borre la carpeta y los casos viejos |
| Responde `429` | Ejecutó la prueba otra vez en menos de 1 minuto (límite de intentos por IP). Espere un minuto |
| `Required request part ...` / `Current request is not a multipart request` | El frontend o la prueba no están enviando `multipart/form-data` |

## 5. Si algo falla, envíeme esto
1. La salida **completa** de `node scripts/prueba-humo.mjs` (o el error de `mvn`).
2. Las **últimas 80 líneas** del log de la aplicación (o las primeras 30 líneas del `Caused by` si no arranca).
3. `java -version` y `mvn -v`.

Con eso puedo ubicar el fallo, corregirlo y ampliar las pruebas.
