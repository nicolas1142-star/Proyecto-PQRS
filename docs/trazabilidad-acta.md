# Trazabilidad: Acta de Inicio → implementación

**Cómo leer la columna "Evidencia"**
- **Probado**: verificado ejecutando código en el entorno donde se construyó (lógica de dominio con 47 pruebas, SQL en MySQL 8 real, pantallas en jsdom contra una API simulada, y el contrato frontend↔backend).
- **Escrito**: código de la capa Spring (controladores, servicios, seguridad) revisado estáticamente pero **todavía no compilado ni ejecutado** (no había acceso a Maven Central). Se valida en cuanto corra `mvn spring-boot:run`.
- **Decisión**: depende de una definición del cliente.

## Requisitos funcionales

| Req. | Estado | Cómo / dónde | Evidencia |
|---|---|---|---|
| RF-01 Radicar desde formulario público | Cubierto | `registrar.html`, `POST /api/publico/pqrs` (sin sesión) | Pantalla probada; endpoint escrito |
| RF-02 Radicado único automático | Cubierto | `SecuenciaRadicado`: una sentencia SQL atómica por año | **Probado**: 200 radicados concurrentes, sin duplicados ni huecos (y se corrigió un deadlock real) |
| RF-03 Adjuntos | Cubierto | Máx. 3 archivos de 5 MB; tipo real por contenido (PDF/PNG/JPG) | Dominio probado |
| RF-04 Validar campos y formatos | Cubierto | Navegador + `ValidadorSolicitud` en el servidor | Probado |
| RF-05 Asignar a responsable o área | Cubierto | Analista: `POST /api/analista/pqrs/{r}/asignar` | Pantalla probada; endpoint escrito |
| RF-06 Responsable ve solo lo suyo | Cubierto | El filtro va en la consulta SQL (`findByRadicadoAndResponsable_Id`); un caso ajeno responde 404 | Escrito |
| RF-07 Comentarios, respuestas y cambios de estado | Cubierto | Responsable y analista | Pantallas probadas |
| RF-08 Cerrar solo con respuesta | Cubierto | `MaquinaEstados` | **Probado** |
| RF-09 Fecha límite por tipo y tiempos configurados | Cubierto | `config_sla` (tipo × prioridad), días hábiles, festivos. Se cuenta desde la **radicación** | Dominio probado. **Decisión:** plazos legales y carga de festivos |
| RF-10 Semáforo de SLA | Cubierto | En tiempo / Próximo a vencer / Vencido | Probado |
| RF-11 Alertas al responsable y a su superior | **Parcial** | En la plataforma: aviso al responsable + panel de alertas del supervisor (tarea horaria). **Sin correo** (el acta dice "correo y/o plataforma"). "Superior" = supervisor general, no una jerarquía por área | Pantallas probadas; tarea escrita |
| RF-12 Historial inmutable | Cubierto | Tabla de eventos de solo inserción + triggers | **Probado en MySQL**: 15 intentos de alteración bloqueados y 9 operaciones legítimas permitidas |
| RF-13 Correo al solicitante al cambiar de estado | **No implementado** | El acta lo pide (prioridad Media) y a la vez excluye del alcance las "notificaciones activas al usuario" | **Decisión** |
| RF-14 Consulta pública por radicado | Cubierto | `consultar.html`; nombre enmascarado; límite de intentos por IP | Pantalla probada |
| RF-15 Reportes por tipo, canal, responsable, estado, cumplimiento y fechas | **Parcial** | Todos los filtros salvo **canal** (no existe canal de origen; el acta lo excluye en el alcance) | Pantalla probada |
| RF-16 Exportar Excel y/o PDF | Cubierto | `.xlsx` real, CSV, e imprimir/guardar PDF desde el navegador. (PDF generado en servidor: no) | **Probado**: el .xlsx abre con una librería independiente |
| RF-17 Configurar tipos, áreas, responsables y SLA | **Parcial** | Áreas, usuarios/responsables, SLA y festivos: sí. **Los tipos de PQRS están fijos en el código** | Pantallas probadas |
| RF-18 Dashboard | Cubierto | Abiertas, vencidas, cerradas (por estado), cumplimiento y tiempo promedio de respuesta (días hábiles) | Pantalla probada |

## Requisitos no funcionales y reglas de negocio

| Req. | Estado | Notas |
|---|---|---|
| RNF-01 Roles | Cubierto | Admin, Supervisor, Analista, Responsable. El acta menciona "agente" y "consulta", que no existen como actores |
| RNF-02 Contraseñas cifradas / HTTPS | Parcial | BCrypt en el código. **HTTPS se configura en el despliegue** (`docs/despliegue.md`) |
| RNF-03 Log inmutable de acciones | Cubierto | Probado en MySQL |
| RNF-04 Protección de datos personales | **Parcial** | Casilla de autorización al radicar, adjuntos cifrados y acceso por rol. Falta la política legal aprobada, plazos de conservación y el procedimiento para ejercer derechos (rectificación/supresión), que chocan con la inalterabilidad. **Requiere revisión jurídica** |
| RNF-05 Disponibilidad 99 % | No aplica al código | Es de infraestructura |
| RNF-06 Respuesta < 3 s | Sin medir | No hay prueba de carga |
| RNF-07 Escalabilidad | Límite conocido | Sesiones, límite de intentos y reportes están en memoria: sirve para **una** instancia |
| RNF-08 Formulario usable en móvil | Parcial | Diseño responsivo; no probado en dispositivos reales |
| RNF-09 Interfaz intuitiva | Sin evaluar | Requiere pruebas con usuarios reales |
| RNF-10 Accesibilidad | Parcial | Etiquetas, teclado, `aria-live`; sin auditoría formal |
| RNF-11 Copias de seguridad | Cubierto | `scripts/respaldo.sh`, **probado** respaldando y restaurando. Falta programarlo en el servidor |
| RNF-12 Documentación | Cubierto | Este README y `docs/` |
| RNF-13 Parámetros sin cambiar código | Parcial | Ver RF-17 |
| RNF-14 Administrador | Cubierto | Panel de administración |
| RNF-15 Responsable reasigna dentro de su equipo | Cubierto | Solo a compañeros de su misma área; no cambia el plazo |
| RNF-16 "Registra casos manuales de otros canales y da respuesta" | **No implementado** | No hay canal de origen ni registro manual. Además contradice RF-06/07, que asignan la respuesta al responsable |
| RNF-17 Ciudadano sin cuenta | Cubierto | |

| Regla de negocio | Estado |
|---|---|
| Inalterabilidad, no eliminar | Cubierto (API + aplicación + MySQL) |
| Respuesta obligatoria para cerrar | Cubierto |
| Información mínima obligatoria | Cubierto |
| Límite de tamaño de adjuntos | Cubierto (5 MB) |
| Cifrado de adjuntos | Cubierto (AES-256-GCM, probado) |
| Alerta automática por incumplimiento | Cubierto en plataforma (sin correo) |
| Restricción de acceso por rol | Cubierto |

## Contradicciones del acta que conviene resolver con el cliente
1. **MySQL vs PostgreSQL**, y "Routes/middlewares" (vocabulario de Express) con un stack Spring Boot.
2. **RF-13 y RF-11 (correos)** frente a "no se incluyen notificaciones activas".
3. **Canal de origen** (RF-15, RNF-16) frente a "no se incluye clasificación por canal".
4. **Cancelar vs. no eliminar:** el analista "rechaza o cancela", pero ninguna PQRS se elimina. Aquí el rechazo es un estado final con historial.
5. **Quién responde:** RNF-16 dice que lo hace el agente; RF-06/07 dicen que el responsable.
6. RNF-14 a RNF-17 son descripciones de roles, no requisitos no funcionales.
