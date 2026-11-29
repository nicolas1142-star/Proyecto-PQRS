import test from 'node:test';
import assert from 'node:assert/strict';
import { abrir, sesiones } from './harness.mjs';

const PDF = (w) => new w.File(['%PDF-1.4 contenido'], 'factura.pdf', { type: 'application/pdf' });

test('registrar: no exige sesión (el ciudadano es público)', async () => {
  const p = await abrir('registrar');
  assert.deepEqual(p.redirecciones, []);
  assert.ok(p.$('#form-registro'));
  assert.equal(p.$$('a').some((a) => /crear cuenta|mis solicitudes/i.test(a.textContent)), false);
});

test('registrar: con datos inválidos muestra errores y NO llama al servidor', async () => {
  const p = await abrir('registrar');
  p.enviar(p.$('#form-registro'));
  assert.match(p.texto('[data-error="tipo"]'), /tipo válido/);
  assert.match(p.texto('[data-error="nombre"]'), /obligatorio/);
  assert.match(p.texto('[data-error="email"]'), /Correo no válido/);
  assert.match(p.texto('[data-error="descripcion"]'), /mínimo 20/);
  assert.match(p.texto('[data-error="evidencia"]'), /al menos un archivo/);
  assert.match(p.texto('[data-error="autorizacion"]'), /autorizar el tratamiento/);
  assert.equal(p.llamadas.length, 0);
});

test('registrar: envía multipart con campos y evidencia, y muestra el radicado', async () => {
  const p = await abrir('registrar', { rutas: { 'POST /api/publico/pqrs': [201, { radicado: 'PQRS-2026-000042', estado: 'Radicada', fechaRadicacion: '2026-11-23T09:30:00', mensaje: 'ok' }] } });
  const f = p.$('#form-registro');
  f.elements.tipo.value = 'Queja'; f.elements.nombre.value = 'Juan Pérez'; f.elements.email.value = 'juan@correo.com';
  f.elements.descripcion.value = 'El cobro de mi factura llegó duplicado este mes.';
  f.elements.autorizacion.checked = true;
  Object.defineProperty(f.elements.evidencia, 'files', { value: [PDF(p.w)] });
  p.enviar(f);
  await p.esperar(() => !p.$('#exito').hidden, 'pantalla de éxito');
  assert.equal(p.texto('.radicado-num'), 'PQRS-2026-000042');
  assert.equal(f.hidden, true);
  const [c] = p.llamadasA('POST', '/api/publico/pqrs');
  assert.equal(c.cuerpo.get('tipo'), 'Queja');
  assert.equal(c.cuerpo.get('email'), 'juan@correo.com');
  assert.equal(c.cuerpo.get('autorizacion'), 'true');
  assert.equal(c.cuerpo.getAll('evidencia').length, 1);
  assert.equal(c.cuerpo.getAll('evidencia')[0].name, 'factura.pdf');
});

test('registrar: muestra los errores por campo que devuelve el servidor', async () => {
  const p = await abrir('registrar', { rutas: { 'POST /api/publico/pqrs': [400, { error: 'Revisa los datos ingresados.', campos: { evidencia: '"x.pdf": solo se permite JPG, PNG o PDF.' } }] } });
  const f = p.$('#form-registro');
  f.elements.tipo.value = 'Queja'; f.elements.nombre.value = 'Juan'; f.elements.email.value = 'j@x.com';
  f.elements.descripcion.value = 'Descripción suficientemente larga para validar.';
  f.elements.autorizacion.checked = true;
  Object.defineProperty(f.elements.evidencia, 'files', { value: [PDF(p.w)] });
  p.enviar(f);
  await p.esperar(() => p.texto('[data-error="evidencia"]') !== '', 'error del servidor');
  assert.match(p.texto('[data-error="evidencia"]'), /solo se permite/);
  assert.equal(p.$('#exito').hidden, true);
});

test('registrar: rechaza en el navegador un archivo de más de 5 MB', async () => {
  const p = await abrir('registrar');
  const f = p.$('#form-registro');
  f.elements.tipo.value = 'Queja'; f.elements.nombre.value = 'Juan'; f.elements.email.value = 'j@x.com';
  f.elements.descripcion.value = 'Descripción suficientemente larga para validar.';
  const grande = new p.w.File([new Uint8Array(5 * 1024 * 1024 + 1)], 'grande.pdf', { type: 'application/pdf' });
  Object.defineProperty(f.elements.evidencia, 'files', { value: [grande] });
  p.enviar(f);
  assert.match(p.texto('[data-error="evidencia"]'), /supera los 5 MB/);
  assert.equal(p.llamadas.length, 0);
});

test('consultar: muestra los datos públicos y la respuesta', async () => {
  const p = await abrir('consultar', { rutas: { 'GET /api/publico/pqrs/PQRS-2026-000001': [200, { radicado: 'PQRS-2026-000001', nombre: 'Juan P**** G****', tipo: 'Queja', estado: 'Respondida', fechaRegistro: '2026-11-23T09:30:00', respuesta: 'Corregimos el cobro.' }] } });
  p.escribir(p.$('#radicado'), ' pqrs-2026-000001 ');
  p.enviar(p.$('#form-consulta'));
  await p.esperar(() => p.$('#resultado article'), 'resultado');
  const t = p.texto('#resultado');
  assert.match(t, /Juan P\*\*\*\* G\*\*\*\*/);
  assert.match(t, /Respondida/);
  assert.match(t, /Corregimos el cobro/);
  assert.doesNotMatch(t, /juan@/);
});

test('consultar: formato inválido no llama al servidor; inexistente muestra el mensaje', async () => {
  const p = await abrir('consultar', { rutas: { 'GET /api/publico/pqrs/PQRS-2026-999999': [404, { error: 'No existe una solicitud con ese radicado.', campos: {} }] } });
  p.escribir(p.$('#radicado'), 'hola'); p.enviar(p.$('#form-consulta'));
  assert.match(p.texto('#resultado'), /formato del radicado/);
  assert.equal(p.llamadas.length, 0);
  p.escribir(p.$('#radicado'), 'PQRS-2026-999999'); p.enviar(p.$('#form-consulta'));
  await p.esperar(() => /No existe/.test(p.texto('#resultado')), 'mensaje 404');
});

test('consultar: un texto malicioso en la respuesta se muestra como texto, no como HTML', async () => {
  const xss = '<img src=x onerror="alert(1)"><script>alert(2)</script>';
  const p = await abrir('consultar', { rutas: { 'GET /api/publico/pqrs/PQRS-2026-000001': [200, { radicado: 'PQRS-2026-000001', nombre: 'A**** B****', tipo: 'Queja', estado: 'Respondida', fechaRegistro: '2026-11-23T09:30:00', respuesta: xss }] } });
  p.escribir(p.$('#radicado'), 'PQRS-2026-000001'); p.enviar(p.$('#form-consulta'));
  await p.esperar(() => p.$('#resultado article'), 'resultado');
  assert.equal(p.$('#resultado img'), null);
  assert.equal(p.$('#resultado script'), null);
  assert.ok(p.texto('#resultado').includes('<img src=x'));
});

test('login: guarda la sesión y redirige al panel de su rol', async () => {
  const p = await abrir('login', { rutas: { 'POST /api/auth/login': [200, sesiones.analista] } });
  p.$('#email').value = 'analista@pqrs.com'; p.$('#password').value = 'Cambiar123!';
  p.enviar(p.$('#form-login'));
  await p.esperar(() => p.redirecciones.length > 0, 'redirección');
  assert.deepEqual(p.redirecciones, ['analista.html']);
  assert.equal(JSON.parse(p.w.sessionStorage.getItem('pqrs_session')).rol, 'analista');
  assert.deepEqual(p.llamadas[0].cuerpo, { email: 'analista@pqrs.com', password: 'Cambiar123!' });
});

test('login: credenciales incorrectas muestran el mensaje y no redirigen', async () => {
  const p = await abrir('login', { rutas: { 'POST /api/auth/login': [401, { error: 'Correo o contraseña incorrectos.', campos: {} }] } });
  p.$('#email').value = 'x@x.com'; p.$('#password').value = 'mala';
  p.enviar(p.$('#form-login'));
  await p.esperar(() => p.texto('[data-error="general"]') !== '', 'mensaje de error');
  assert.match(p.texto('[data-error="general"]'), /incorrectos/);
  assert.deepEqual(p.redirecciones, []);
  assert.equal(p.w.sessionStorage.getItem('pqrs_session'), null);
});

test('guard: sin sesión → login; con otro rol → inicio', async () => {
  let p = await abrir('responsable');
  assert.deepEqual(p.redirecciones, ['login.html']);
  p = await abrir('admin', { sesion: sesiones.analista });
  assert.deepEqual(p.redirecciones, ['index.html']);
});

test('sesión vencida (401) en una ruta interna limpia la sesión y vuelve al login', async () => {
  const p = await abrir('analista', { sesion: sesiones.analista, rutas: { 'GET /api/analista/pendientes': [401, null] } });
  await p.esperar(() => p.redirecciones.includes('login.html'), 'redirección por 401');
  assert.equal(p.w.sessionStorage.getItem('pqrs_session'), null);
});

test('cuenta: valida coincidencia y política de contraseña, y la cambia', async () => {
  const p = await abrir('cuenta', { sesion: sesiones.analista, rutas: { 'POST /api/auth/cambiar-clave': [204, null] } });
  const f = p.$('#form-clave');
  f.elements.actual.value = 'Cambiar123!'; f.elements.nueva.value = 'corta'; f.elements.nueva2.value = 'otra';
  p.enviar(f);
  assert.match(p.texto('[data-error="nueva"]'), /mínimo 8/);
  assert.match(p.texto('[data-error="nueva2"]'), /no coinciden/);
  assert.equal(p.llamadas.length, 0);
  f.elements.nueva.value = 'Segura1234'; f.elements.nueva2.value = 'Segura1234';
  p.enviar(f);
  await p.esperar(() => p.llamadas.length === 1, 'llamada de cambio');
  assert.deepEqual(p.llamadas[0].cuerpo, { actual: 'Cambiar123!', nueva: 'Segura1234' });
  await p.esperar(() => /actualizada/.test(p.texto('#resultado')), 'confirmación');
});

test('registrar: sin autorizar el tratamiento de datos no se envía (RNF-04)', async () => {
  const p = await abrir('registrar');
  const f = p.$('#form-registro');
  f.elements.tipo.value = 'Queja'; f.elements.nombre.value = 'Juan'; f.elements.email.value = 'j@x.com';
  f.elements.descripcion.value = 'Descripción suficientemente larga para validar.';
  Object.defineProperty(f.elements.evidencia, 'files', { value: [PDF(p.w)] });
  p.enviar(f);
  assert.match(p.texto('[data-error="autorizacion"]'), /autorizar el tratamiento de tus datos/);
  assert.equal(p.llamadas.length, 0);
  assert.ok(/tratamiento de mis datos personales/.test(p.texto('label.check')));
});
