import test from 'node:test';
import assert from 'node:assert/strict';
import { abrir, sesiones, resumen, detalle } from './harness.mjs';

const RAD = 'PQRS-2026-000001';

// ============================== ANALISTA ==============================
const rutasAnalista = (det, extra = {}) => ({
  'GET /api/analista/pendientes': [200, [resumen()]],
  [`GET /api/seguimiento/pqrs/${RAD}`]: [200, det],
  'GET /api/seguimiento/areas': [200, [{ id: 1, nombre: 'Atención al Cliente' }, { id: 2, nombre: 'Facturación' }]],
  'GET /api/analista/responsables?areaId=1': [200, [{ id: 4, nombre: 'María López', area: 'Atención al Cliente' }]],
  ...extra,
});

test('analista: lista las pendientes y abre la ficha con validar y rechazar (sin asignar)', async () => {
  const p = await abrir('analista', { sesion: sesiones.analista, rutas: rutasAnalista(detalle()) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1, 'fila de la lista');
  assert.match(p.texto('#lista'), /PQRS-2026-000001/);
  p.$('#lista tbody tr').click();
  await p.esperar(() => !p.$('#detalle').hidden, 'ficha');
  assert.match(p.texto('#detalle'), /El cobro de mi factura llegó duplicado/);
  assert.match(p.texto('#detalle'), /factura\.pdf/);
  assert.ok(p.$('form[data-accion="validar"]'));
  assert.ok(p.$('form[data-accion="rechazar"]'));
  assert.equal(p.$('form[data-accion="asignar"]'), null);
  assert.equal(p.$('#detalle a[href="/api/adjuntos/7"]').getAttribute('target'), '_blank');
});

test('analista: validar envía el tipo elegido y, al quedar validada, aparece el formulario de asignar', async () => {
  const validada = detalle({ validada: true, tipoClasificado: 'Reclamo' });
  const p = await abrir('analista', { sesion: sesiones.analista, rutas: rutasAnalista(detalle(), { [`POST /api/analista/pqrs/${RAD}/validar`]: [200, validada] }) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => p.$('form[data-accion="validar"]'));
  const f = p.$('form[data-accion="validar"]');
  assert.equal(p.$('select', f).value, 'Queja');           // preselecciona el tipo original
  p.elegir(p.$('select', f), 'Reclamo');
  p.escribir(p.$('textarea', f), 'Es un reclamo por cobro');
  p.enviar(f);
  await p.esperar(() => p.$('form[data-accion="asignar"]'), 'formulario de asignar');
  assert.deepEqual(p.llamadasA('POST', '/api/analista/pqrs')[0].cuerpo, { tipo: 'Reclamo', observaciones: 'Es un reclamo por cobro' });
  assert.match(p.texto('#aviso'), /Solicitud validada/);
  assert.equal(p.$('form[data-accion="validar"]'), null);
});

test('analista: asignar carga responsables del área elegida y envía ids numéricos', async () => {
  const validada = detalle({ validada: true, tipoClasificado: 'Queja' });
  const asignada = detalle({ validada: true, estadoCodigo: 'ASIGNADA', estado: 'Asignada', prioridad: 'Alta', area: 'Atención al Cliente', responsable: 'María López', fechaLimite: '2026-12-01', semaforo: 'En tiempo' });
  const p = await abrir('analista', { sesion: sesiones.analista, rutas: rutasAnalista(validada, { [`POST /api/analista/pqrs/${RAD}/asignar`]: [200, asignada] }) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => p.$('form[data-accion="asignar"]'));
  const f = p.$('form[data-accion="asignar"]');
  const [area, resp, prio] = p.$$('select', f);
  await p.esperar(() => area.options.length === 3, 'áreas cargadas');
  p.elegir(area, '1');
  await p.esperar(() => resp.options.length === 2, 'responsables cargados');
  p.elegir(resp, '4'); p.elegir(prio, 'Alta');
  p.enviar(f);
  await p.esperar(() => /Solicitud asignada/.test(p.texto('#aviso')), 'confirmación');
  assert.deepEqual(p.llamadasA('POST', '/api/analista/pqrs')[0].cuerpo, { areaId: 1, responsableId: 4, prioridad: 'Alta' });
  // ya asignada: se ofrece REASIGNAR, no validar
  assert.match(p.texto('form[data-accion="asignar"] h3'), /Reasignar/);
  assert.match(p.texto('#detalle'), /2026-12-01|1 dic|dic/i);
});

test('analista: asignar sin elegir área/responsable no llama al servidor', async () => {
  const p = await abrir('analista', { sesion: sesiones.analista, rutas: rutasAnalista(detalle({ validada: true, tipoClasificado: 'Queja' })) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => p.$('form[data-accion="asignar"]'));
  const antes = p.llamadas.length;
  p.enviar(p.$('form[data-accion="asignar"]'));
  assert.match(p.texto('form[data-accion="asignar"]'), /Selecciona el área y el responsable/);
  assert.equal(p.llamadas.length, antes);
});

test('analista: muestra el error de regla de negocio del servidor dentro del formulario', async () => {
  const p = await abrir('analista', { sesion: sesiones.analista, rutas: rutasAnalista(detalle(), { [`POST /api/analista/pqrs/${RAD}/rechazar`]: [400, { error: 'Revisa los datos ingresados.', campos: { motivo: 'Indica el motivo del rechazo (mínimo 10 caracteres).' } }] }) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => p.$('form[data-accion="rechazar"]'));
  const f = p.$('form[data-accion="rechazar"]');
  p.escribir(p.$('textarea', f), 'corto');
  p.enviar(f);
  await p.esperar(() => /mínimo 10 caracteres/.test(p.texto('form[data-accion="rechazar"]')), 'error del servidor');
});

test('analista: una solicitud rechazada ya no ofrece acciones', async () => {
  const p = await abrir('analista', { sesion: sesiones.analista, rutas: rutasAnalista(detalle({ estadoCodigo: 'RECHAZADA', estado: 'Rechazada' }, { respuesta: 'Falta la evidencia.' })) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => !p.$('#detalle').hidden);
  assert.equal(p.$$('#detalle form').length, 0);
  assert.match(p.texto('#detalle'), /Falta la evidencia/);
});

test('analista: el nombre del solicitante con HTML no se interpreta', async () => {
  const d = detalle(); d.nombreSolicitante = '<b id="inyectado">X</b>';
  const p = await abrir('analista', { sesion: sesiones.analista, rutas: rutasAnalista(d) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => !p.$('#detalle').hidden);
  assert.equal(p.$('#inyectado'), null);
});

// ============================== RESPONSABLE ==============================
const asignadaA = (extra = {}) => ({ validada: true, tipoClasificado: 'Queja', prioridad: 'Alta', area: 'Atención al Cliente', responsable: 'María López', fechaLimite: '2026-12-01', semaforo: 'Vencido', ...extra });
const rutasResp = (det, extra = {}) => ({
  'GET /api/responsable/pqrs': [200, [resumen(asignadaA({ estadoCodigo: 'ASIGNADA', estado: 'Asignada' }))]],
  [`GET /api/responsable/pqrs/${RAD}`]: [200, det], ...extra,
});

test('responsable: lista sus casos con el semáforo y muestra su área', async () => {
  const p = await abrir('responsable', { sesion: sesiones.responsable, rutas: rutasResp(detalle()) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  assert.match(p.texto('#area'), /Atención al Cliente/);
  assert.equal(p.texto('#lista .sem-bad'), 'Vencido');
});

test('responsable: los botones salen de siguientesEstados y no hay "Cerrada" desde Asignada', async () => {
  const det = detalle(asignadaA({ estadoCodigo: 'ASIGNADA', estado: 'Asignada' }), { siguientesEstados: [{ valor: 'EN_GESTION', etiqueta: 'En Gestión' }] });
  const p = await abrir('responsable', { sesion: sesiones.responsable, rutas: rutasResp(det, { [`POST /api/responsable/pqrs/${RAD}/estado`]: [200, detalle(asignadaA({ estadoCodigo: 'EN_GESTION', estado: 'En Gestión' }), { siguientesEstados: [{ valor: 'RESPONDIDA', etiqueta: 'Respondida' }] })] }) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => p.$('form[data-accion="EN_GESTION"]'));
  assert.equal(p.$('form[data-accion="CERRADA"]'), null);
  assert.equal(p.$('form[data-accion="RESPONDIDA"]'), null);
  p.enviar(p.$('form[data-accion="EN_GESTION"]'));
  await p.esperar(() => p.$('form[data-accion="responder"]'), 'formulario de respuesta');
  assert.deepEqual(p.llamadasA('POST', '/api/responsable/pqrs')[0].cuerpo, { estado: 'EN_GESTION' });
});

test('responsable: responder exige texto y envía estado + respuesta', async () => {
  const det = detalle(asignadaA({ estadoCodigo: 'EN_GESTION', estado: 'En Gestión' }), { siguientesEstados: [{ valor: 'RESPONDIDA', etiqueta: 'Respondida' }] });
  const resp = detalle(asignadaA({ estadoCodigo: 'RESPONDIDA', estado: 'Respondida' }), { respuesta: 'Corregimos el cobro.', siguientesEstados: [{ valor: 'CERRADA', etiqueta: 'Atendida / Cerrada' }] });
  const p = await abrir('responsable', { sesion: sesiones.responsable, rutas: rutasResp(det, { [`POST /api/responsable/pqrs/${RAD}/estado`]: [200, resp] }) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => p.$('form[data-accion="responder"]'));
  const f = p.$('form[data-accion="responder"]');
  p.enviar(f);                                                  // vacío
  assert.match(p.texto('form[data-accion="responder"]'), /Escribe la respuesta/);
  assert.equal(p.llamadasA('POST', '/api/responsable').length, 0);
  p.escribir(p.$('textarea', f), 'Corregimos el cobro.');
  p.enviar(f);
  await p.esperar(() => /Respuesta registrada/.test(p.texto('#aviso')), 'confirmación');
  assert.deepEqual(p.llamadasA('POST', '/api/responsable/pqrs')[0].cuerpo, { estado: 'RESPONDIDA', respuesta: 'Corregimos el cobro.' });
  assert.match(p.texto('#detalle'), /Corregimos el cobro/);
  assert.ok(p.$('form[data-accion="CERRADA"]'));               // ahora sí puede cerrar
});

test('responsable: un caso cerrado no ofrece ninguna acción; uno ajeno devuelve 404', async () => {
  let p = await abrir('responsable', { sesion: sesiones.responsable, rutas: rutasResp(detalle(asignadaA({ estadoCodigo: 'CERRADA', estado: 'Atendida / Cerrada' }), { respuesta: 'ok' })) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => !p.$('#detalle').hidden);
  assert.equal(p.$$('#detalle form').length, 0);

  p = await abrir('responsable', { sesion: sesiones.responsable, rutas: rutasResp(null, { [`GET /api/responsable/pqrs/${RAD}`]: [404, { error: 'No existe una solicitud con ese radicado.', campos: {} }] }) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => /No existe una solicitud/.test(p.texto('#aviso')));
});

// ============================== SUPERVISOR ==============================
const dash = { total: 12, abiertas: 5, enTiempo: 2, proximasAVencer: 1, vencidas: 2, cumplidas: 6, incumplidas: 2, porcentajeCumplimiento: 75.0, tiempoPromedioRespuestaDias: 3.5, alertasSinVer: 2,
  porEstado: [{ clave: 'Radicada', total: 3 }, { clave: 'Asignada', total: 4 }], porTipo: [{ clave: 'Queja', total: 8 }], porArea: [{ clave: 'Facturación', total: 4 }, { clave: 'Sin asignar', total: 3 }] };
const alertas = [
  { id: 5, radicado: 'PQRS-2026-000003', tipo: 'Vencida', estado: 'En Gestión', prioridad: 'Alta', area: 'Facturación', responsable: 'Carlos Gómez', fechaLimite: '2026-11-20', diasRetraso: 2, creadaEn: '2026-11-22T10:00:00', vista: false },
  { id: 6, radicado: 'PQRS-2026-000009', tipo: 'Vencida', estado: 'Atendida / Cerrada', prioridad: 'Alta', area: 'Facturación', responsable: 'Carlos Gómez', fechaLimite: '2026-11-10', diasRetraso: 8, creadaEn: '2026-11-12T10:00:00', vista: true },
];

test('supervisor: muestra el resumen, los gráficos y filtra alertas de casos ya cerrados', async () => {
  const p = await abrir('supervisor', { sesion: sesiones.supervisor, rutas: { 'GET /api/supervisor/dashboard': [200, dash], 'GET /api/supervisor/alertas': [200, alertas] } });
  await p.esperar(() => p.$$('#tarjetas .tarjeta').length === 8, 'tarjetas');
  assert.match(p.texto('#tarjetas'), /75%/);
  assert.match(p.texto('#tarjetas'), /3\.5 d.*Tiempo promedio de respuesta/);
  assert.equal(p.$$('#barras .barra-fila').length, 5);
  assert.equal(p.$$('#alertas tbody tr').length, 1);          // por defecto: solo casos abiertos
  const check = p.$('#solo-abiertas'); check.checked = false; check.dispatchEvent(new p.w.Event('change'));
  assert.equal(p.$$('#alertas tbody tr').length, 2);
});

test('supervisor: marcar vista y revisar vencimientos llaman a la API y recargan', async () => {
  const p = await abrir('supervisor', { sesion: sesiones.supervisor, rutas: { 'GET /api/supervisor/dashboard': [200, dash], 'GET /api/supervisor/alertas': [200, alertas],
    'POST /api/supervisor/alertas/5/vista': [204, null], 'POST /api/supervisor/alertas/recalcular': [200, { nuevas: 2 }] } });
  await p.esperar(() => p.$$('#alertas tbody tr').length === 1);
  p.$('#alertas button').click();
  await p.esperar(() => p.llamadasA('POST', '/api/supervisor/alertas/5/vista').length === 1, 'marcar vista');
  p.$('#recalcular').click();
  await p.esperar(() => /2 alerta/.test(p.texto('#aviso')), 'mensaje de recálculo');
  assert.ok(p.llamadasA('GET', '/api/supervisor/alertas').length >= 3);   // carga inicial + 2 recargas
});

test('supervisor: el rol responsable no entra', async () => {
  const p = await abrir('supervisor', { sesion: sesiones.responsable });
  assert.deepEqual(p.redirecciones, ['index.html']);
});

// ============================== REPORTES ==============================
const fila = (extra = {}) => ({ radicado: 'PQRS-2026-000001', tipo: 'Queja', estado: 'Atendida / Cerrada', area: 'Facturación', responsable: 'Carlos Gómez', prioridad: 'Alta',
  fechaRadicacion: '2026-11-02T09:00:00', fechaLimite: '2026-11-09', fechaRespuesta: '2026-11-06T15:00:00', cumplimiento: 'Cumplido', diasRetraso: 0, ...extra });

test('reportes: envía los filtros, muestra el resumen y arma el enlace del CSV', async () => {
  const p = await abrir('reportes', { sesion: sesiones.supervisor, rutas: {
    'GET /api/seguimiento/areas': [200, [{ id: 2, nombre: 'Facturación' }]],
    'GET /api/supervisor/reporte': [200, [fila(), fila({ radicado: 'PQRS-2026-000002', cumplimiento: 'Incumplido', diasRetraso: 3 }), fila({ radicado: 'PQRS-2026-000003', cumplimiento: 'En curso' })]] } });
  await p.esperar(() => p.$('#f-area').options.length === 2, 'áreas');
  p.$('#f-desde').value = '2026-11-01'; p.$('#f-hasta').value = '2026-11-30';
  p.elegir(p.$('#f-estado'), 'CERRADA'); p.elegir(p.$('#f-tipo'), 'Queja'); p.elegir(p.$('#f-area'), '2');
  p.enviar(p.$('#form-reporte'));
  await p.esperar(() => p.$$('#tabla tbody tr').length === 3, 'filas');
  const url = p.llamadasA('GET', '/api/supervisor/reporte')[0].url;
  const q = new URL(url, 'http://x').searchParams;
  assert.deepEqual([q.get('desde'), q.get('hasta'), q.get('estado'), q.get('tipo'), q.get('areaId')], ['2026-11-01', '2026-11-30', 'CERRADA', 'Queja', '2']);
  assert.match(p.texto('#resumen'), /3 solicitud\(es\) · Cumplidas: 1 · Incumplidas: 1 · En curso: 1/);
  assert.ok(p.$('#descargar').getAttribute('href').startsWith('/api/supervisor/reporte.csv?desde=2026-11-01'));
  assert.equal(p.$('#acciones-reporte').hidden, false);
  p.$('#imprimir').click();
  assert.equal(p.impresiones(), 1);
});

test('reportes: sin filtros no manda parámetros vacíos; errores del servidor se muestran', async () => {
  const p = await abrir('reportes', { sesion: sesiones.admin, rutas: { 'GET /api/seguimiento/areas': [200, []],
    'GET /api/supervisor/reporte': [400, { error: 'Revisa los datos ingresados.', campos: { desde: 'La fecha inicial no puede ser posterior a la final.' } }] } });
  p.enviar(p.$('#form-reporte'));
  await p.esperar(() => /posterior a la final/.test(p.texto('#aviso')), 'error');
  assert.equal(p.llamadasA('GET', '/api/supervisor/reporte')[0].url, '/api/supervisor/reporte');
});

// ============================== SEGUIMIENTO ==============================
test('seguimiento: es de solo lectura (sin formularios) y filtra por estado', async () => {
  const p = await abrir('seguimiento', { sesion: sesiones.admin, rutas: {
    'GET /api/seguimiento/pqrs': [200, [resumen(), resumen({ radicado: 'PQRS-2026-000002' })]],
    'GET /api/seguimiento/pqrs?estado=RADICADA': [200, [resumen()]],
    [`GET /api/seguimiento/pqrs/${RAD}`]: [200, detalle()] } });
  await p.esperar(() => p.$$('#lista tbody tr').length === 2);
  p.elegir(p.$('#filtro'), 'RADICADA');
  await p.esperar(() => p.$$('#lista tbody tr').length === 1, 'filtrado');
  p.$('#lista tbody tr').click();
  await p.esperar(() => !p.$('#detalle').hidden);
  assert.equal(p.$$('#detalle form').length, 0);
});

// ============================== NUEVO: RF-11 / RNF-15 / RF-15 / RF-16 ==============================
test('responsable: ve un aviso en la plataforma si tiene casos vencidos o próximos a vencer (RF-11)', async () => {
  const lista = [resumen(asignadaA({ estadoCodigo: 'ASIGNADA', estado: 'Asignada', semaforo: 'Vencido' })),
    resumen(asignadaA({ radicado: 'PQRS-2026-000002', estadoCodigo: 'EN_GESTION', estado: 'En Gestión', semaforo: 'Próximo a vencer' })),
    resumen(asignadaA({ radicado: 'PQRS-2026-000003', estadoCodigo: 'EN_GESTION', estado: 'En Gestión', semaforo: 'En tiempo' }))];
  const p = await abrir('responsable', { sesion: sesiones.responsable, rutas: { 'GET /api/responsable/pqrs': [200, lista] } });
  await p.esperar(() => p.$$('#lista tbody tr').length === 3);
  assert.match(p.texto('#alertas-resp'), /1 caso\(s\) vencido\(s\) y 1 próximo\(s\) a vencer/);
});

test('responsable: sin casos en riesgo no hay aviso', async () => {
  const p = await abrir('responsable', { sesion: sesiones.responsable, rutas: { 'GET /api/responsable/pqrs': [200, [resumen(asignadaA({ estadoCodigo: 'EN_GESTION', estado: 'En Gestión', semaforo: 'En tiempo' }))]] } });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  assert.equal(p.texto('#alertas-resp'), '');
});

test('responsable: reasigna a un compañero de su área y el caso sale de su lista (RNF-15)', async () => {
  const det = detalle(asignadaA({ estadoCodigo: 'EN_GESTION', estado: 'En Gestión' }), { siguientesEstados: [{ valor: 'RESPONDIDA', etiqueta: 'Respondida' }] });
  const p = await abrir('responsable', { sesion: sesiones.responsable, rutas: rutasResp(det, {
    'GET /api/responsable/companeros': [200, [{ id: 5, nombre: 'Pedro Ruiz', area: 'Atención al Cliente' }]],
    [`POST /api/responsable/pqrs/${RAD}/reasignar`]: [200, det] }) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => p.$('form[data-accion="reasignar"]'));
  const f = p.$('form[data-accion="reasignar"]');
  const sel = p.$('select', f);
  await p.esperar(() => sel.options.length === 2, 'compañeros');
  p.enviar(f);                                                   // sin elegir
  assert.match(p.texto('form[data-accion="reasignar"]'), /Selecciona a un compañero/);
  assert.equal(p.llamadasA('POST', '/api/responsable').length, 0);
  p.elegir(sel, '5'); p.enviar(f);
  await p.esperar(() => /Caso reasignado/.test(p.texto('#aviso')), 'confirmación');
  assert.deepEqual(p.llamadasA('POST', '/api/responsable/pqrs')[0].cuerpo, { responsableId: 5 });
  assert.equal(p.$('#detalle').hidden, true);                    // el caso ya no es suyo
  assert.ok(p.llamadasA('GET', '/api/responsable/pqrs').length >= 2);   // la lista se recargó
});

test('responsable: el error de "solo tu área" del servidor se ve en el formulario', async () => {
  const det = detalle(asignadaA({ estadoCodigo: 'ASIGNADA', estado: 'Asignada' }), { siguientesEstados: [] });
  const p = await abrir('responsable', { sesion: sesiones.responsable, rutas: rutasResp(det, {
    'GET /api/responsable/companeros': [200, [{ id: 8, nombre: 'Otro', area: 'X' }]],
    [`POST /api/responsable/pqrs/${RAD}/reasignar`]: [400, { error: 'Revisa los datos ingresados.', campos: { responsableId: 'Solo puedes reasignar a alguien de tu misma área.' } }] }) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => p.$('form[data-accion="reasignar"]'));
  const f = p.$('form[data-accion="reasignar"]');
  await p.esperar(() => p.$('select', f).options.length === 2);
  p.elegir(p.$('select', f), '8'); p.enviar(f);
  await p.esperar(() => /misma área/.test(p.texto('form[data-accion="reasignar"]')), 'error del servidor');
  assert.equal(p.$('#detalle').hidden, false);
});

test('responsable: un caso respondido no ofrece reasignar', async () => {
  const det = detalle(asignadaA({ estadoCodigo: 'RESPONDIDA', estado: 'Respondida' }), { respuesta: 'ok', siguientesEstados: [{ valor: 'CERRADA', etiqueta: 'Atendida / Cerrada' }] });
  const p = await abrir('responsable', { sesion: sesiones.responsable, rutas: rutasResp(det) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => !p.$('#detalle').hidden);
  assert.equal(p.$('form[data-accion="reasignar"]'), null);
});

test('analista: un caso En Gestión se puede REASIGNAR (no se ofrece validar)', async () => {
  const enGestion = detalle({ validada: true, tipoClasificado: 'Queja', estadoCodigo: 'EN_GESTION', estado: 'En Gestión', prioridad: 'Alta', area: 'Atención al Cliente', responsable: 'María López', fechaLimite: '2026-12-01' });
  const p = await abrir('analista', { sesion: sesiones.analista, rutas: rutasAnalista(enGestion) });
  await p.esperar(() => p.$$('#lista tbody tr').length === 1);
  p.$('#lista tbody tr').click();
  await p.esperar(() => p.$('form[data-accion="asignar"]'));
  assert.match(p.texto('form[data-accion="asignar"] h3'), /Reasignar/);
  assert.equal(p.$('form[data-accion="validar"]'), null);
});

test('reportes: filtra por responsable y ofrece Excel (.xlsx) y CSV con los mismos filtros', async () => {
  const p = await abrir('reportes', { sesion: sesiones.supervisor, rutas: {
    'GET /api/seguimiento/areas': [200, [{ id: 2, nombre: 'Facturación' }]],
    'GET /api/seguimiento/responsables': [200, [{ id: 6, nombre: 'Carlos Gómez', area: 'Facturación' }]],
    'GET /api/supervisor/reporte': [200, [fila()]] } });
  await p.esperar(() => p.$('#f-responsable').options.length === 2, 'responsables');
  p.elegir(p.$('#f-responsable'), '6');
  p.enviar(p.$('#form-reporte'));
  await p.esperar(() => p.$$('#tabla tbody tr').length === 1);
  assert.equal(new URL(p.llamadasA('GET', '/api/supervisor/reporte')[0].url, 'http://x').searchParams.get('responsableId'), '6');
  assert.ok(p.$('#descargar-xlsx').getAttribute('href').startsWith('/api/supervisor/reporte.xlsx?responsableId=6'));
  assert.ok(p.$('#descargar').getAttribute('href').startsWith('/api/supervisor/reporte.csv?responsableId=6'));
});
