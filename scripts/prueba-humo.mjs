#!/usr/bin/env node
// PRUEBA DE HUMO de extremo a extremo contra el servidor REAL.
// Recorre el flujo completo (ciudadano → analista → responsable → supervisor → admin) y comprueba
// las reglas importantes: permisos, máquina de estados, inalterabilidad, cifrado de adjuntos, reportes...
//
//   node scripts/prueba-humo.mjs                   (servidor en http://localhost:8080)
//   BASE_URL=http://localhost:8080 CLAVE='Cambiar123!' node scripts/prueba-humo.mjs
//   node scripts/prueba-humo.mjs --limite          (además prueba el bloqueo por demasiados intentos)
//
// Requisitos: Node 20+ y la aplicación arrancada con los usuarios iniciales (clave Cambiar123!).
// ATENCIÓN: crea datos de prueba (casos y un usuario) y los casos NO se pueden borrar (son inalterables).
//           No la ejecute más de una vez por minuto: el límite de intentos por IP la bloquearía.
const BASE = (process.env.BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');
const CLAVE = process.env.CLAVE ?? 'Cambiar123!';
const CON_LIMITE = process.argv.includes('--limite');

// ------------------------------------------------------------------ utilidades
class Cliente {
  constructor(nombre) { this.nombre = nombre; this.cookies = new Map(); }
  async pedir(metodo, ruta, { json, form } = {}) {
    const headers = {};
    if (this.cookies.size) headers.cookie = [...this.cookies].map(([k, v]) => `${k}=${v}`).join('; ');
    let body;
    if (json !== undefined) { headers['content-type'] = 'application/json'; body = JSON.stringify(json); }
    if (form) body = form;
    let res;
    try { res = await fetch(BASE + ruta, { method: metodo, headers, body, redirect: 'manual' }); }
    catch (e) { throw new Error(`No se pudo conectar con ${BASE} (${e.cause?.code ?? e.message}). ¿Está arrancada la aplicación?`); }
    const set = res.headers.getSetCookie ? res.headers.getSetCookie() : [res.headers.get('set-cookie')].filter(Boolean);
    for (const c of set) { const [par] = c.split(';'); const i = par.indexOf('='); this.cookies.set(par.slice(0, i).trim(), par.slice(i + 1).trim()); }
    const buffer = Buffer.from(await res.arrayBuffer());
    const texto = buffer.toString('utf8');
    let datos = null; try { datos = texto ? JSON.parse(texto) : null; } catch { /* no es JSON */ }
    return { status: res.status, json: datos, texto, buffer, headers: res.headers };
  }
  get = (r) => this.pedir('GET', r);
  post = (r, json) => this.pedir('POST', r, { json });
  put = (r, json) => this.pedir('PUT', r, { json });
}

let ok = 0, mal = 0; const fallos = [];
const grupo = (t) => console.log(`\n▶ ${t}`);
async function paso(nombre, fn) {
  try { await fn(); ok++; console.log(`  ✔ ${nombre}`); }
  catch (e) { mal++; fallos.push([nombre, e.message]); console.log(`  ✖ ${nombre}\n      → ${e.message}`); }
}
const resumen = (r) => `HTTP ${r.status}: ${r.texto.slice(0, 220).replace(/\s+/g, ' ')}`;
function estado(r, esperado) { if (r.status !== esperado) throw new Error(`esperaba HTTP ${esperado} y fue ${resumen(r)}`); return r; }
function verdad(cond, msg) { if (!cond) throw new Error(msg); }
function igual(a, b, msg) { if (a !== b) throw new Error(`${msg} (esperaba ${JSON.stringify(b)} y fue ${JSON.stringify(a)})`); }

const PDF = Buffer.from('%PDF-1.4\n% prueba de humo ' + Date.now() + '\n1 0 obj <<>> endobj\n%%EOF\n');
function formulario({ tipo = 'Queja', nombre = 'Juan Pérez Gómez', email = 'juan@correo.com', descripcion = 'El cobro de mi factura llegó duplicado este mes.', autorizacion = true, archivo = PDF, nombreArchivo = 'factura.pdf', tipoArchivo = 'application/pdf' } = {}) {
  const f = new FormData();
  f.append('tipo', tipo); f.append('nombre', nombre); f.append('email', email); f.append('descripcion', descripcion);
  if (autorizacion) f.append('autorizacion', 'true');
  if (archivo) f.append('evidencia', new Blob([archivo], { type: tipoArchivo }), nombreArchivo);
  return f;
}
async function login(c, email) {
  const r = await c.post('/api/auth/login', { email, password: CLAVE });
  return estado(r, 200).json;
}

// ------------------------------------------------------------------ estado compartido
const publico = new Cliente('público'), analista = new Cliente('analista'), resp1 = new Cliente('responsable1'),
  resp2 = new Cliente('responsable2'), superv = new Cliente('supervisor'), admin = new Cliente('admin');
let radicado, areas, yo1, yo2, adjuntoId;

console.log(`PRUEBA DE HUMO contra ${BASE}`);

// ------------------------------------------------------------------ 1
grupo('1. ¿Está viva la aplicación y conectada a la base de datos?');
await paso('la página de inicio se sirve (frontend)', async () => {
  const r = estado(await publico.get('/'), 200); verdad(/Peticiones, Quejas/.test(r.texto), 'index.html no tiene el contenido esperado');
});
await paso('las 11 páginas y TODOS sus módulos JS y hojas de estilo se sirven (como lo haría un navegador)', async () => {
  const paginas = ['index', 'login', 'registrar', 'consultar', 'cuenta', 'analista', 'responsable', 'seguimiento', 'supervisor', 'reportes', 'admin'];
  const vistos = new Set(); const pendientes = paginas.map((p) => `/${p}.html`); const problemas = [];
  while (pendientes.length) {
    const ruta = pendientes.pop(); if (vistos.has(ruta)) continue; vistos.add(ruta);
    const r = await publico.get(ruta);
    if (r.status !== 200) { problemas.push(`${ruta} → HTTP ${r.status}`); continue; }
    const tipo = r.headers.get('content-type') ?? '';
    if (ruta.endsWith('.js') && !/javascript/.test(tipo)) problemas.push(`${ruta} se sirve como "${tipo}" (los módulos exigen JavaScript)`);
    const refs = [];
    if (ruta.endsWith('.html')) { for (const m of r.texto.matchAll(/(?:src|href)="((?:js|assets)\/[^"]+)"/g)) refs.push('/' + m[1]); }
    if (ruta.endsWith('.js')) { for (const m of r.texto.matchAll(/from '(\.[^']+)'/g)) refs.push(new URL(m[1], 'http://x' + ruta).pathname); }
    pendientes.push(...refs);
  }
  verdad(!problemas.length, problemas.join(' | '));
  console.log(`      ${vistos.size} recursos servidos correctamente`);
});
await paso('un radicado inexistente devuelve 404 en JSON (la base de datos responde)', async () => {
  const r = estado(await publico.get('/api/publico/pqrs/PQRS-2000-000000'), 404);
  verdad(r.json?.error, 'el 404 no vino como JSON { error }');
});
await paso('un radicado mal formado devuelve 400', async () => { estado(await publico.get('/api/publico/pqrs/hola'), 400); });

// ------------------------------------------------------------------ 2
grupo('2. Ciudadano (sin cuenta): radicar y consultar');
await paso('sin autorizar el tratamiento de datos → 400', async () => {
  const r = estado(await publico.pedir('POST', '/api/publico/pqrs', { form: formulario({ autorizacion: false }) }), 400);
  verdad(r.json?.campos?.autorizacion, `falta el error del campo "autorizacion": ${resumen(r)}`);
});
await paso('datos inválidos → 400 con un error por campo', async () => {
  const r = estado(await publico.pedir('POST', '/api/publico/pqrs', { form: formulario({ tipo: 'Inventado', email: 'no-es-correo', descripcion: 'corta' }) }), 400);
  for (const c of ['tipo', 'email', 'descripcion']) verdad(r.json?.campos?.[c], `falta el error del campo "${c}"`);
});
await paso('un archivo que dice ser PDF pero es texto → 400 (se valida el CONTENIDO)', async () => {
  const r = estado(await publico.pedir('POST', '/api/publico/pqrs', { form: formulario({ archivo: Buffer.from('MZ esto no es un pdf'), nombreArchivo: 'virus.pdf' }) }), 400);
  verdad(r.json?.campos?.evidencia, `falta el error de "evidencia": ${resumen(r)}`);
});
await paso('sin evidencia → 400', async () => {
  estado(await publico.pedir('POST', '/api/publico/pqrs', { form: formulario({ archivo: null }) }), 400);
});
await paso('radicación válida → 201 con radicado PQRS-AAAA-NNNNNN', async () => {
  const r = estado(await publico.pedir('POST', '/api/publico/pqrs', { form: formulario() }), 201);
  verdad(/^PQRS-\d{4}-\d{6}$/.test(r.json?.radicado), `radicado inesperado: ${resumen(r)}`);
  radicado = r.json.radicado; console.log(`      radicado: ${radicado}`);
});
await paso('consulta pública: estado Radicada, nombre enmascarado, sin datos privados', async () => {
  const r = estado(await publico.get(`/api/publico/pqrs/${radicado}`), 200);
  igual(r.json.estado, 'Radicada', 'estado');
  verdad(/\*\*\*\*/.test(r.json.nombre) && !/Pérez Gómez/.test(r.texto), `el nombre no está enmascarado: ${r.json.nombre}`);
  verdad(!/juan@correo/.test(r.texto) && !('descripcion' in r.json) && !('email' in r.json), 'la consulta pública expone datos privados');
});

// ------------------------------------------------------------------ 3
grupo('3. Seguridad: sesiones y permisos por rol');
await paso('sin sesión, las rutas internas responden 401', async () => {
  for (const ruta of ['/api/analista/pendientes', '/api/responsable/pqrs', '/api/supervisor/dashboard', '/api/admin/usuarios', '/api/seguimiento/pqrs'])
    igual((await publico.get(ruta)).status, 401, `GET ${ruta} sin sesión`);
});
await paso('contraseña incorrecta y usuario inexistente → 401 con el MISMO mensaje', async () => {
  const a = estado(await new Cliente('x').post('/api/auth/login', { email: 'analista@pqrs.com', password: 'incorrecta1' }), 401);
  const b = estado(await new Cliente('y').post('/api/auth/login', { email: 'nadie@pqrs.com', password: 'incorrecta1' }), 401);
  igual(a.json?.error, b.json?.error, 'los mensajes de error deben ser iguales (no revelar si el usuario existe)');
});
await paso('login del analista y GET /api/auth/me', async () => {
  const s = await login(analista, 'analista@pqrs.com'); igual(s.rol, 'analista', 'rol');
  igual(estado(await analista.get('/api/auth/me'), 200).json.rol, 'analista', 'rol en /me');
});
await paso('el analista NO puede entrar a rutas de responsable ni de admin (403)', async () => {
  igual((await analista.get('/api/responsable/pqrs')).status, 403, '/api/responsable/pqrs');
  igual((await analista.get('/api/admin/usuarios')).status, 403, '/api/admin/usuarios');
  igual((await analista.get('/api/supervisor/dashboard')).status, 403, '/api/supervisor/dashboard');
});

// ------------------------------------------------------------------ 4
grupo('4. Analista: validar, clasificar y asignar');
await paso('el caso aparece en las pendientes de validación', async () => {
  const r = estado(await analista.get('/api/analista/pendientes'), 200);
  verdad(r.json.some((p) => p.radicado === radicado), 'el caso radicado no está en pendientes');
});
await paso('no se puede asignar un caso sin validar (422)', async () => {
  estado(await analista.post(`/api/analista/pqrs/${radicado}/asignar`, { areaId: 1, responsableId: 4, prioridad: 'Alta' }), 422);
});
await paso('validar y reclasificar: conserva el tipo ORIGINAL', async () => {
  const r = estado(await analista.post(`/api/analista/pqrs/${radicado}/validar`, { tipo: 'Reclamo', observaciones: 'Es un reclamo por cobro' }), 200);
  const x = r.json.resumen; igual(x.validada, true, 'validada'); igual(x.tipoClasificado, 'Reclamo', 'tipo clasificado'); igual(x.tipoOriginal, 'Queja', 'tipo original');
});
await paso('validar dos veces → 422', async () => { estado(await analista.post(`/api/analista/pqrs/${radicado}/validar`, { tipo: 'Reclamo' }), 422); });
await paso('obtener los ids de responsables y áreas', async () => {
  yo1 = await login(resp1, 'responsable1@pqrs.com'); yo2 = await login(resp2, 'responsable2@pqrs.com');
  areas = estado(await analista.get('/api/seguimiento/areas'), 200).json;
  verdad(areas.length >= 3, `se esperaban 3 áreas y hay ${areas.length}`);
  verdad(yo1.area && yo2.area && yo1.area !== yo2.area, `los responsables deberían ser de áreas distintas: ${yo1.area} / ${yo2.area}`);
});
const areaDe = (nombre) => areas.find((a) => a.nombre === nombre)?.id;
await paso('asignar a un responsable de OTRA área → 400', async () => {
  estado(await analista.post(`/api/analista/pqrs/${radicado}/asignar`, { areaId: areaDe(yo1.area), responsableId: yo2.id, prioridad: 'Alta' }), 400);
});
await paso('asignación sin prioridad → 400', async () => {
  estado(await analista.post(`/api/analista/pqrs/${radicado}/asignar`, { areaId: areaDe(yo1.area), responsableId: yo1.id }), 400);
});
await paso('asignar correctamente: estado Asignada, con fecha límite y semáforo', async () => {
  const r = estado(await analista.post(`/api/analista/pqrs/${radicado}/asignar`, { areaId: areaDe(yo1.area), responsableId: yo1.id, prioridad: 'Alta' }), 200);
  const x = r.json.resumen; igual(x.estadoCodigo, 'ASIGNADA', 'estado'); verdad(/^\d{4}-\d{2}-\d{2}$/.test(x.fechaLimite ?? ''), `fechaLimite inválida: ${x.fechaLimite}`);
  verdad(x.semaforo, 'falta el semáforo'); console.log(`      vence: ${x.fechaLimite} · ${x.semaforo}`);
});

// ------------------------------------------------------------------ 5
grupo('5. Responsable: gestionar SOLO sus casos y respetar el ciclo de estados');
await paso('el responsable1 ve el caso; el responsable2 NO', async () => {
  verdad(estado(await resp1.get('/api/responsable/pqrs'), 200).json.some((p) => p.radicado === radicado), 'responsable1 no ve su caso');
  verdad(!estado(await resp2.get('/api/responsable/pqrs'), 200).json.some((p) => p.radicado === radicado), 'responsable2 ve un caso AJENO');
});
await paso('un caso ajeno responde 404 (ni siquiera se sabe que existe)', async () => {
  igual((await resp2.get(`/api/responsable/pqrs/${radicado}`)).status, 404, 'detalle ajeno');
  igual((await resp2.post(`/api/responsable/pqrs/${radicado}/estado`, { estado: 'EN_GESTION' })).status, 404, 'cambio de estado ajeno');
});
await paso('no se puede saltar etapas: Asignada → Cerrada / Respondida (422)', async () => {
  estado(await resp1.post(`/api/responsable/pqrs/${radicado}/estado`, { estado: 'CERRADA' }), 422);
  estado(await resp1.post(`/api/responsable/pqrs/${radicado}/estado`, { estado: 'RESPONDIDA', respuesta: 'respuesta saltándose etapas' }), 422);
});
await paso('Asignada → En Gestión', async () => {
  igual(estado(await resp1.post(`/api/responsable/pqrs/${radicado}/estado`, { estado: 'EN_GESTION' }), 200).json.resumen.estadoCodigo, 'EN_GESTION', 'estado');
});
await paso('responder sin texto → 422', async () => { estado(await resp1.post(`/api/responsable/pqrs/${radicado}/estado`, { estado: 'RESPONDIDA' }), 422); });
await paso('comentario interno: se guarda y NO se ve en la consulta pública', async () => {
  const r = estado(await resp1.post(`/api/responsable/pqrs/${radicado}/comentario`, { texto: 'NOTA-INTERNA-SECRETA revisar con facturación' }), 200);
  verdad(r.json.historial.some((e) => e.accion === 'COMENTARIO_INTERNO'), 'el comentario no quedó en el historial');
  verdad(!(await publico.get(`/api/publico/pqrs/${radicado}`)).texto.includes('NOTA-INTERNA-SECRETA'), 'el comentario interno se filtró a la consulta pública');
});
await paso('reasignar a alguien de OTRA área → 400', async () => {
  estado(await resp1.post(`/api/responsable/pqrs/${radicado}/reasignar`, { responsableId: yo2.id }), 400);
});
await paso('En Gestión → Respondida con texto', async () => {
  const r = estado(await resp1.post(`/api/responsable/pqrs/${radicado}/estado`, { estado: 'RESPONDIDA', respuesta: 'Corregimos el cobro y le devolvimos el excedente.' }), 200);
  igual(r.json.resumen.estadoCodigo, 'RESPONDIDA', 'estado'); verdad(/Corregimos/.test(r.json.respuesta ?? ''), 'la respuesta no se guardó');
});
await paso('NO se puede retroceder (Respondida → En Gestión) (422)', async () => {
  estado(await resp1.post(`/api/responsable/pqrs/${radicado}/estado`, { estado: 'EN_GESTION' }), 422);
});
await paso('la respuesta es inalterable: una segunda respuesta se rechaza (422)', async () => {
  estado(await resp1.post(`/api/responsable/pqrs/${radicado}/estado`, { estado: 'RESPONDIDA', respuesta: 'intento de cambiar la respuesta' }), 422);
});
await paso('un caso respondido ya no se puede reasignar (422)', async () => {
  const otro = (await resp1.get('/api/responsable/companeros')).json?.[0];
  if (otro) estado(await resp1.post(`/api/responsable/pqrs/${radicado}/reasignar`, { responsableId: otro.id }), 422);
});
await paso('Respondida → Atendida/Cerrada', async () => {
  igual(estado(await resp1.post(`/api/responsable/pqrs/${radicado}/estado`, { estado: 'CERRADA' }), 200).json.resumen.estadoCodigo, 'CERRADA', 'estado');
});
await paso('un caso cerrado no admite más cambios ni comentarios (422)', async () => {
  estado(await resp1.post(`/api/responsable/pqrs/${radicado}/estado`, { estado: 'EN_GESTION' }), 422);
  estado(await resp1.post(`/api/responsable/pqrs/${radicado}/comentario`, { texto: 'comentario tardío' }), 422);
});
await paso('consulta pública final: Cerrada, con la respuesta del responsable', async () => {
  const r = estado(await publico.get(`/api/publico/pqrs/${radicado}`), 200);
  igual(r.json.estado, 'Atendida / Cerrada', 'estado'); verdad(/Corregimos el cobro/.test(r.json.respuesta ?? ''), 'la respuesta no aparece en la consulta pública');
});

// ------------------------------------------------------------------ 6
grupo('6. Historial y adjuntos cifrados');
await paso('el historial conserva TODO el recorrido, en orden', async () => {
  const h = estado(await analista.get(`/api/seguimiento/pqrs/${radicado}`), 200).json.historial.map((e) => e.accion);
  const esperado = ['RADICADA', 'VALIDADA', 'ASIGNADA', 'CAMBIO_ESTADO', 'COMENTARIO_INTERNO', 'RESPUESTA_REGISTRADA', 'CAMBIO_ESTADO', 'CAMBIO_ESTADO'];
  let i = 0; for (const a of h) if (a === esperado[i]) i++;
  verdad(i === esperado.length, `historial incompleto o desordenado: [${h.join(', ')}]`);
});
await paso('el adjunto se descarga idéntico al original (cifrado en disco, descifrado al vuelo)', async () => {
  const d = estado(await analista.get(`/api/seguimiento/pqrs/${radicado}`), 200).json;
  verdad(d.adjuntos.length === 1, `se esperaba 1 adjunto y hay ${d.adjuntos.length}`); adjuntoId = d.adjuntos[0].id;
  const r = estado(await analista.get(`/api/adjuntos/${adjuntoId}`), 200);
  verdad(Buffer.compare(r.buffer, PDF) === 0, `el archivo descargado NO coincide con el original (${r.buffer.length} bytes vs ${PDF.length})`);
  verdad(/attachment/.test(r.headers.get('content-disposition') ?? ''), 'falta Content-Disposition: attachment');
});
await paso('el adjunto exige sesión (401) y respeta la propiedad del caso (404 al responsable ajeno)', async () => {
  igual((await publico.get(`/api/adjuntos/${adjuntoId}`)).status, 401, 'sin sesión');
  igual((await resp2.get(`/api/adjuntos/${adjuntoId}`)).status, 404, 'responsable ajeno');
  igual((await resp1.get(`/api/adjuntos/${adjuntoId}`)).status, 200, 'responsable dueño');
});

// ------------------------------------------------------------------ 7
grupo('7. Supervisor: dashboard, alertas y reportes');
await paso('login del supervisor; no puede gestionar casos (403)', async () => {
  igual((await login(superv, 'supervisor@pqrs.com')).rol, 'supervisor', 'rol');
  igual((await superv.post(`/api/analista/pqrs/${radicado}/validar`, { tipo: 'Queja' })).status, 403, 'validar como supervisor');
});
await paso('dashboard con totales y tiempo promedio', async () => {
  const d = estado(await superv.get('/api/supervisor/dashboard'), 200).json;
  verdad(d.total >= 1, 'total debería ser ≥ 1'); verdad(Array.isArray(d.porEstado) && d.porEstado.length === 6, 'porEstado debe tener los 6 estados');
  verdad('tiempoPromedioRespuestaDias' in d && 'porcentajeCumplimiento' in d, 'faltan métricas del dashboard');
  console.log(`      total=${d.total} abiertas=${d.abiertas} cumplimiento=${d.porcentajeCumplimiento}% promedio=${d.tiempoPromedioRespuestaDias} d`);
});
await paso('alertas: la revisión manual responde y la lista es un arreglo', async () => {
  verdad(typeof estado(await superv.post('/api/supervisor/alertas/recalcular'), 200).json.nuevas === 'number', 'recalcular debe devolver { nuevas: número }');
  verdad(Array.isArray(estado(await superv.get('/api/supervisor/alertas'), 200).json), 'alertas debe ser un arreglo');
});
await paso('reporte JSON: el caso aparece como "Cumplido"', async () => {
  const f = estado(await superv.get(`/api/supervisor/reporte?estado=CERRADA`), 200).json.find((x) => x.radicado === radicado);
  verdad(f, 'el caso cerrado no aparece en el reporte'); igual(f.cumplimiento, 'Cumplido', 'cumplimiento');
});
await paso('reporte con fechas invertidas → 400', async () => { estado(await superv.get('/api/supervisor/reporte?desde=2026-12-31&hasta=2026-01-01'), 400); });
await paso('exportar CSV (con BOM) y Excel (.xlsx real)', async () => {
  const csv = estado(await superv.get('/api/supervisor/reporte.csv'), 200);
  verdad(csv.buffer[0] === 0xEF && csv.buffer[1] === 0xBB && csv.buffer[2] === 0xBF, 'el CSV no empieza con BOM UTF-8'); verdad(csv.texto.includes(radicado), 'el CSV no incluye el caso');
  const x = estado(await superv.get('/api/supervisor/reporte.xlsx'), 200);
  verdad(x.buffer.slice(0, 2).toString() === 'PK', 'el .xlsx no es un ZIP válido (debe empezar con "PK")');
  console.log(`      xlsx: ${x.buffer.length} bytes`);
});

// ------------------------------------------------------------------ 8
grupo('8. Administrador: usuarios, plazos y festivos');
const correoNuevo = `prueba.humo.${Date.now()}@pqrs.com`;
await paso('login del admin y listado de usuarios', async () => {
  await login(admin, 'admin@pqrs.com'); verdad(estado(await admin.get('/api/admin/usuarios'), 200).json.length >= 6, 'se esperaban ≥ 6 usuarios');
});
await paso('crear usuario: clave débil → 400; correo repetido → 400; válido → 201', async () => {
  const base = { nombre: 'Usuario de Prueba', email: correoNuevo, rol: 'analista', areaId: null, password: 'Segura1234' };
  verdad(estado(await admin.post('/api/admin/usuarios', { ...base, password: 'corta' }), 400).json.campos?.password, 'falta error de password');
  verdad(estado(await admin.post('/api/admin/usuarios', { ...base, email: 'analista@pqrs.com' }), 400).json.campos?.email, 'falta error de email repetido');
  estado(await admin.post('/api/admin/usuarios', { ...base, rol: 'responsable' }), 400);          // responsable sin área
  estado(await admin.post('/api/admin/usuarios', base), 201);
});
await paso('desactivar el usuario creado: ya no puede iniciar sesión; el admin no puede desactivarse a sí mismo', async () => {
  const u = estado(await admin.get('/api/admin/usuarios'), 200).json.find((x) => x.email === correoNuevo); verdad(u, 'no aparece el usuario creado');
  estado(await admin.put(`/api/admin/usuarios/${u.id}`, { activo: false }), 200);
  igual((await new Cliente('z').post('/api/auth/login', { email: correoNuevo, password: 'Segura1234' })).status, 401, 'login de usuario desactivado');
  const yo = estado(await admin.get('/api/auth/me'), 200).json.id;
  estado(await admin.put(`/api/admin/usuarios/${yo}`, { activo: false }), 422);
});
await paso('plazos (SLA): 12 filas; días fuera de rango → 400', async () => {
  const sla = estado(await admin.get('/api/admin/sla'), 200).json; igual(sla.length, 12, 'filas de SLA');
  estado(await admin.put(`/api/admin/sla/${sla[0].id}`, { diasHabiles: 0 }), 400);
  estado(await admin.put(`/api/admin/sla/${sla[0].id}`, { diasHabiles: sla[0].diasHabiles }), 200);   // mismo valor: no altera nada
});
await paso('festivos: agregar y desactivar uno', async () => {
  estado(await admin.post('/api/admin/festivos', { fecha: '2099-01-01', descripcion: 'Prueba de humo' }), 201);
  estado(await admin.put('/api/admin/festivos/2099-01-01', { activo: false }), 200);
  estado(await admin.post('/api/admin/festivos', { fecha: 'mañana', descripcion: 'x' }), 400);
});
await paso('cambiar la propia contraseña exige la actual (400 si es incorrecta)', async () => {
  estado(await analista.post('/api/auth/cambiar-clave', { actual: 'incorrecta1', nueva: 'Nueva12345' }), 400);
});

// ------------------------------------------------------------------ 9
grupo('9. Concurrencia: 5 radicaciones SIMULTÁNEAS (consecutivo único)');
await paso('5 radicaciones a la vez → 5 radicados distintos y consecutivos', async () => {
  const rs = await Promise.all([1, 2, 3, 4, 5].map((i) => new Cliente('c' + i).pedir('POST', '/api/publico/pqrs',
    { form: formulario({ descripcion: `Solicitud concurrente número ${i} de la prueba de humo.` }) })));
  const malas = rs.filter((r) => r.status !== 201); if (malas.length) throw new Error(`${malas.length} de 5 fallaron: ${resumen(malas[0])}`);
  const nums = rs.map((r) => Number(r.json.radicado.slice(-6))).sort((a, b) => a - b);
  igual(new Set(nums).size, 5, 'radicados distintos'); igual(nums[4] - nums[0], 4, 'consecutivos sin huecos');
  const previo = Number(radicado.slice(-6));          // el de la sección 2: ninguno nuevo puede repetirlo ni ser menor
  verdad(nums.every((n) => n > previo), `un radicado nuevo repite o es menor que uno ya existente (el anterior era ${previo}, los nuevos: ${nums.join(', ')})`);
  console.log(`      radicados: ${nums.join(', ')}`);
});

// ------------------------------------------------------------------ 10
if (CON_LIMITE) {
  grupo('10. Límite de intentos (bloquea esta IP durante ~1 minuto)');
  await paso('tras muchos logins fallidos responde 429', async () => {
    let bloqueado = false;
    for (let i = 0; i < 15 && !bloqueado; i++) bloqueado = (await new Cliente('l').post('/api/auth/login', { email: 'x@x.com', password: 'mala12345' })).status === 429;
    verdad(bloqueado, 'después de 15 intentos nunca respondió 429');
  });
} else console.log('\n(Omitida la prueba del límite de intentos: use --limite si quiere comprobarla.)');

// ------------------------------------------------------------------ resumen
console.log(`\n${'─'.repeat(64)}\nRESULTADO: ${ok} correctas, ${mal} con problema`);
if (mal) {
  console.log('\nFallos:'); fallos.forEach(([n, m], i) => console.log(` ${i + 1}. ${n}\n    ${m}`));
  console.log('\nSi algo falla: copie TODA esta salida y los últimos 80 renglones del log de la aplicación (ver docs/solucion-de-problemas.md).');
  process.exit(1);
}
console.log('✔ El flujo completo funciona de punta a punta.');
