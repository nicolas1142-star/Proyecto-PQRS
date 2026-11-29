# Sistema de Gestión de PQRS

Proyecto completo alineado con el Acta de Inicio: **backend** Spring Boot 4.1 + MySQL 8 y **frontend** (HTML/CSS/JS sin frameworks) servido por el mismo backend.

- El **ciudadano** radica y consulta **sin cuenta**.
- El **personal** entra con sesión y según su rol: **Analista** (valida, clasifica, asigna), **Responsable** (gestiona y responde sus casos), **Supervisor** (alertas, dashboard, reportes) y **Administrador** (usuarios, áreas, plazos, festivos).
- Los casos son **inalterables**: nada se edita ni se borra, y todo queda en un historial.

## Qué está probado y qué no (léase primero)

| Parte | Estado | Cómo se verificó |
|---|---|---|
| Lógica de dominio (`dominio/`): máquina de estados, plazos, cifrado AES-GCM, validadores, CSV, Excel | **Probada** | 47 pruebas JUnit 5 (ejecutadas con un mini-ejecutor, porque no había acceso a Maven Central) |
| Base de datos: migración, triggers, permisos, consecutivo | **Probada en MySQL 8 real** | `scripts/probar-triggers.sh` (15 alteraciones bloqueadas, 9 operaciones legítimas permitidas) y `scripts/probar-radicado-concurrente.sh` (200 radicados simultáneos, sin duplicados) |
| Archivo `.xlsx` de reportes | **Probado** | Abierto con una librería independiente |
| Respaldo y restauración | **Probado** | Respaldo → restauración en otra base → comparación (incluye triggers) |
| Pantallas del frontend (11 páginas) | **Probadas** | 47 pruebas en jsdom que escriben, hacen clic y envían contra una API simulada; se comprobó con mutaciones que las pruebas detectan errores |
| Contrato frontend ↔ backend | **Probado** | `frontend-tests/contrato.py`: las 42 rutas y los campos de cada DTO coinciden |
| Prueba de humo de extremo a extremo (`scripts/prueba-humo.mjs`) | **Probada contra un servidor simulado** | 52 comprobaciones; detecta 8 fallos graves introducidos a propósito (saltar estados, ver casos ajenos, filtrar comentarios internos, adjunto corrupto, radicados repetidos...) |
| **Capa Spring** (controladores, servicios, seguridad, entidades JPA) | **Escrita, NO ejecutada** | Solo revisión estática. **La prueba de humo aún no se ha corrido contra el backend real: es el siguiente paso** |

Es normal que el primer `mvn spring-boot:run` pida algún ajuste menor (Spring Boot 4 cambió nombres de starters y de algunas clases). Los bugs que quedan, si los hay, están en esa capa: **ejecútela y pruebe el flujo completo** antes de dar nada por terminado. Los pasos de abajo y los scripts están pensados para eso.

## Arranque
Requisitos: JDK 17+, Maven 3.9+ y Docker (solo para MySQL local).
```bash
docker compose up -d          # MySQL 8.4: base `pqrs`, usuarios `pqrs_app` (sin DELETE) y `pqrs_backup` (solo lectura)
mvn spring-boot:run           # perfil "dev": aplica la migración V1 y crea los usuarios iniciales
```
Abra http://localhost:8080. Usuarios de desarrollo (clave `Cambiar123!`, definida en `application-dev.properties`):

| Correo | Rol |
|---|---|
| `analista@pqrs.com` | Analista |
| `responsable1@pqrs.com` (Atención al Cliente), `responsable2@…` (Facturación), `responsable3@…` (Soporte) | Responsable |
| `supervisor@pqrs.com` | Supervisor |
| `admin@pqrs.com` | Administrador |

### Verificar que funciona (prueba de humo automática)
Con la aplicación arrancada, en otra terminal:
```bash
node scripts/prueba-humo.mjs            # recorre ciudadano → analista → responsable → supervisor → admin
```
Imprime ✔/✖ por cada regla y, si algo falla, qué se esperaba y qué llegó. **No la ejecute más de una vez por minuto** (límite de intentos) y recuerde que deja casos de prueba (los casos no se pueden borrar). Si falla algo o la aplicación no arranca, vea **`docs/solucion-de-problemas.md`**.

### Ver las pantallas sin Java ni Docker
```bash
node scripts/servidor-simulado.mjs      # http://localhost:8080 — datos simulados en memoria, NO es el backend real
```
Sirve para explorar la interfaz con los mismos usuarios (clave `Cambiar123!`). Todo se pierde al detenerlo.

### Recorrido manual para comprobar que todo funciona
1. **Sin sesión**: `registrar.html` → radicar con un PDF → anotar el radicado → `consultar.html`.
2. **Analista**: validar (y reclasificar) → asignar a un responsable → mirar el historial.
3. **Responsable**: ver solo sus casos → *En Gestión* → responder → cerrar.
4. **Reglas** (deben fallar con mensaje): cerrar sin respuesta · retroceder un estado · abrir un caso ajeno · radicar sin autorizar los datos.
5. **Supervisor**: dashboard, "Revisar vencimientos ahora", reportes y descarga en Excel.
6. **Admin**: crear un usuario, cambiar un plazo, agregar un festivo, **cargar los festivos oficiales**.

## Pruebas
```bash
mvn test                                        # pruebas de dominio (JUnit 5)
cd frontend-tests && npm install && npm test    # pantallas (jsdom, sin servidor)
python3 frontend-tests/contrato.py              # rutas y campos frontend ↔ backend
node scripts/prueba-humo.mjs                    # flujo completo contra el servidor ARRANCADO (real o simulado)
CONFIRMAR=si ROOT_CMD="mysql -h127.0.0.1 -uroot -proot_dev" HOST_ARGS="-h127.0.0.1" ./scripts/probar-triggers.sh
CONFIRMAR=si ROOT_CMD="mysql -h127.0.0.1 -uroot -proot_dev" HOST_ARGS="-h127.0.0.1" ./scripts/probar-radicado-concurrente.sh
```
Los dos últimos **vacían tablas**: solo en desarrollo.

## Estructura
```
src/main/java/com/pqrs/
  dominio/       reglas puras, sin Spring (estados, plazos, cifrado, validadores, CSV, Excel)
  modelo/        entidades JPA          repositorio/  Spring Data
  servicio/      casos de uso           api/          controladores REST + DTO + errores
  seguridad/     sesión, BCrypt, roles
src/main/resources/
  db/migration/V1__esquema_inicial.sql   tablas, triggers y datos de partida (Flyway)
  static/        frontend (11 páginas)
frontend-tests/  pruebas de pantallas + verificador de contrato
scripts/         prueba de humo, servidor simulado, respaldo y pruebas contra MySQL
docs/            solucion-de-problemas.md · trazabilidad-acta.md · despliegue.md
```

## Inalterabilidad en tres capas
1. **API:** no existe `PUT`/`DELETE` sobre una PQRS.
2. **Aplicación:** `updatable=false` en el contenido radicado, `@Immutable` en historial/respuesta/adjuntos, y todo cambio de estado pasa por `MaquinaEstados` (sin saltos ni retrocesos; *Respondida* y *Cerrada* exigen respuesta).
3. **Base de datos:** triggers MySQL + el usuario de la aplicación no tiene permiso `DELETE`.

## Seguridad
Sesión por cookie `HttpOnly` + `SameSite=Lax` · contraseñas con BCrypt · adjuntos cifrados con AES-256-GCM (tipo validado por contenido, huella SHA-256 verificada al descargar) · el responsable solo ve lo suyo (filtro en la consulta SQL) · límite de intentos por IP en login, radicación y consulta · el frontend nunca usa `innerHTML` (probado contra XSS) · CSV con protección contra inyección de fórmulas.

## Decisiones tomadas que hay que CONFIRMAR con el cliente
- **El plazo corre desde la radicación**, no desde la asignación. Los plazos (5/10/15 días hábiles por prioridad) son los del prototipo: confirme los legales/internos en *Admin → Plazos*.
- **Festivos:** la tabla está vacía a propósito. **Cárguela** o los plazos solo excluirán fines de semana.
- **Supervisor y Admin solo observan**: no mueven estados.
- **Cierra el Responsable** (Respondida → Cerrada).
- **Rechazar es definitivo**; el motivo lo ve el ciudadano. Para ese caso se radica una solicitud nueva.
- **Una sola respuesta por caso**, sin edición.
- **El texto de autorización de datos personales es un marcador**: debe redactarlo la entidad.
- El **radicado es consecutivo y enumerable**: se mitiga con límite de intentos; considere pedir un código de verificación al radicar.

## Lo que NO está implementado (ver `docs/trazabilidad-acta.md`)
- **Correos** (RF-13, y las alertas por correo de RF-11): el acta se contradice con su propio alcance.
- **Canal de origen** y **registro manual de casos** (RF-15, RNF-16): idem.
- **Tipos de PQRS configurables** (RF-17): hoy son Petición, Queja, Reclamo y Sugerencia fijos en el código.
- **PDF generado en servidor** (hoy: `.xlsx`, CSV, o imprimir/guardar como PDF desde el navegador).
- **Cambio forzado de contraseña** en el primer ingreso (el usuario puede cambiarla en *Mi cuenta*).
- Escalado a varias instancias (sesiones y límite de intentos en memoria).

## Siguientes pasos sugeridos
1. Ejecutar la aplicación y recorrer los 6 pasos de arriba; corregir lo que aparezca en la capa Spring.
2. Pruebas de integración (MockMvc + Testcontainers) para la capa Spring.
3. Resolver con el cliente las contradicciones del acta y la lista de "Decisiones".
4. Cargar festivos, ajustar plazos, redactar el texto legal y programar el respaldo (`docs/despliegue.md`).
5. Revisión jurídica de la protección de datos (RNF-04) y prueba con usuarios reales (RNF-09, RNF-08).
