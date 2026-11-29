import test from 'node:test';
import assert from 'node:assert/strict';
import { abrir, sesiones } from './harness.mjs';

const usuarios = [
  { id: 1, nombre: 'Administrador', email: 'admin@pqrs.com', rol: 'admin', areaId: null, area: null, activo: true },
  { id: 4, nombre: 'María López', email: 'responsable1@pqrs.com', rol: 'responsable', areaId: 1, area: 'Atención al Cliente', activo: true },
];
const areas = [{ id: 1, nombre: 'Atención al Cliente', activa: true }, { id: 2, nombre: 'Facturación', activa: true }, { id: 3, nombre: 'Antigua', activa: false }];
const base = (extra = {}) => ({ 'GET /api/admin/usuarios': [200, usuarios], 'GET /api/admin/areas': [200, areas], ...extra });
const tab = (p, id) => p.$(`.tab[data-tab="${id}"]`).click();
const boton = (p, texto, raiz) => p.$$('button', raiz).find((b) => b.textContent.trim() === texto);

test('admin: solo entra el administrador', async () => {
  assert.deepEqual((await abrir('admin', { sesion: sesiones.supervisor })).redirecciones, ['index.html']);
  assert.deepEqual((await abrir('admin')).redirecciones, ['login.html']);
});

test('admin: lista usuarios; crea uno con área numérica y recarga', async () => {
  const p = await abrir('admin', { sesion: sesiones.admin, rutas: base({ 'POST /api/admin/usuarios': [201, { ...usuarios[1], id: 9 }] }) });
  await p.esperar(() => p.$$('#contenido tbody tr').length === 2, 'tabla de usuarios');
  assert.match(p.texto('#contenido'), /Responsable de área/);
  const f = p.$('form[data-accion="nuevo-usuario"]');
  const e = (n) => p.$(`#nuevo-usuario-${n}`);
  assert.equal(e('areaId').options.length, 3);              // "Sin área" + 2 áreas ACTIVAS (la inactiva no aparece)
  e('nombre').value = 'Pedro Ruiz'; e('email').value = 'pedro@pqrs.com'; e('password').value = 'Segura1234';
  p.elegir(e('rol'), 'responsable'); p.elegir(e('areaId'), '2');
  p.enviar(f);
  await p.esperar(() => /Usuario creado/.test(p.texto('#aviso')), 'confirmación');
  assert.deepEqual(p.llamadasA('POST', '/api/admin/usuarios')[0].cuerpo,
    { nombre: 'Pedro Ruiz', email: 'pedro@pqrs.com', rol: 'responsable', areaId: 2, password: 'Segura1234' });
});

test('admin: errores de campo del servidor aparecen bajo cada campo', async () => {
  const p = await abrir('admin', { sesion: sesiones.admin, rutas: base({ 'POST /api/admin/usuarios': [400, { error: 'Revisa los datos ingresados.', campos: { email: 'Ya existe una cuenta con ese correo.', password: 'La contraseña debe tener letras y números.' } }] }) });
  await p.esperar(() => p.$('form[data-accion="nuevo-usuario"]'));
  p.enviar(p.$('form[data-accion="nuevo-usuario"]'));
  await p.esperar(() => p.texto('form[data-accion="nuevo-usuario"] [data-error="email"]') !== '', 'error de email');
  assert.match(p.texto('form[data-accion="nuevo-usuario"] [data-error="email"]'), /Ya existe/);
  assert.match(p.texto('form[data-accion="nuevo-usuario"] [data-error="password"]'), /letras y números/);
});

test('admin: desactivar usuario envía activo=false; editar envía rol y área', async () => {
  const p = await abrir('admin', { sesion: sesiones.admin, rutas: base({ 'PUT /api/admin/usuarios/4': [200, usuarios[1]] }) });
  await p.esperar(() => p.$$('#contenido tbody tr').length === 2);
  const fila = p.$$('#contenido tbody tr')[1];
  boton(p, 'Desactivar', fila).click();
  await p.esperar(() => p.llamadasA('PUT', '/api/admin/usuarios/4').length === 1, 'desactivar');
  assert.deepEqual(p.llamadasA('PUT', '/api/admin/usuarios/4')[0].cuerpo, { activo: false });

  await p.esperar(() => p.$$('#contenido tbody tr').length === 2);
  boton(p, 'Editar', p.$$('#contenido tbody tr')[1]).click();
  const f = p.$('form[data-accion="editar-usuario"]');
  assert.ok(f);
  p.elegir(p.$('#editar-usuario-rol'), 'analista'); p.elegir(p.$('#editar-usuario-areaId'), '');
  p.enviar(f);
  await p.esperar(() => p.llamadasA('PUT', '/api/admin/usuarios/4').length === 2, 'guardar edición');
  assert.deepEqual(p.llamadasA('PUT', '/api/admin/usuarios/4')[1].cuerpo, { nombre: 'María López', rol: 'analista', areaId: null });
});

test('admin: restablecer clave valida la política antes de llamar al servidor', async () => {
  const p = await abrir('admin', { sesion: sesiones.admin, rutas: base({ 'POST /api/admin/usuarios/4/clave': [204, null] }) });
  await p.esperar(() => p.$$('#contenido tbody tr').length === 2);
  boton(p, 'Clave', p.$$('#contenido tbody tr')[1]).click();
  const f = p.$('form[data-accion="clave-usuario"]');
  p.$('#clave-usuario-nueva').value = 'corta'; p.enviar(f);
  await p.esperar(() => /mínimo 8/.test(p.texto('form[data-accion="clave-usuario"]')), 'error local');
  assert.equal(p.llamadasA('POST', '/api/admin/usuarios/4/clave').length, 0);
  p.$('#clave-usuario-nueva').value = 'Temporal123'; p.enviar(f);
  await p.esperar(() => p.llamadasA('POST', '/api/admin/usuarios/4/clave').length === 1);
  assert.deepEqual(p.llamadasA('POST', '/api/admin/usuarios/4/clave')[0].cuerpo, { nueva: 'Temporal123' });
});

test('admin: áreas — crea, y no permite desactivar con responsables (error del servidor visible)', async () => {
  const p = await abrir('admin', { sesion: sesiones.admin, rutas: base({
    'POST /api/admin/areas': [201, { id: 5, nombre: 'Jurídica', activa: true }],
    'PUT /api/admin/areas/1': [422, { error: 'No se puede desactivar: el área tiene responsables activos. Muévelos o desactívalos primero.', campos: {} }] }) });
  await p.esperar(() => p.$('.tab[data-tab="areas"]'));
  tab(p, 'areas');
  await p.esperar(() => p.$$('#contenido tbody tr').length === 3, 'tabla de áreas');
  p.$('#nueva-area-nombre').value = 'Jurídica'; p.enviar(p.$('form[data-accion="nueva-area"]'));
  await p.esperar(() => p.llamadasA('POST', '/api/admin/areas').length === 1);
  assert.deepEqual(p.llamadasA('POST', '/api/admin/areas')[0].cuerpo, { nombre: 'Jurídica' });
  await p.esperar(() => p.$$('#contenido tbody tr').length === 3);
  boton(p, 'Desactivar', p.$$('#contenido tbody tr')[0]).click();
  await p.esperar(() => /responsables activos/.test(p.texto('#aviso')), 'error de regla');
  assert.deepEqual(p.llamadasA('PUT', '/api/admin/areas/1')[0].cuerpo, { activa: false });
});

test('admin: plazos — guarda el número de días como entero', async () => {
  const sla = [{ id: 3, tipo: 'Queja', prioridad: 'Alta', diasHabiles: 5 }, { id: 4, tipo: 'Queja', prioridad: 'Media', diasHabiles: 10 }];
  const p = await abrir('admin', { sesion: sesiones.admin, rutas: base({ 'GET /api/admin/sla': [200, sla], 'PUT /api/admin/sla/3': [200, { ...sla[0], diasHabiles: 7 }] }) });
  await p.esperar(() => p.$('.tab[data-tab="sla"]'));
  tab(p, 'sla');
  await p.esperar(() => p.$$('input[data-sla]').length === 2, 'tabla de plazos');
  const input = p.$('input[data-sla="3"]'); input.value = '7';
  boton(p, 'Guardar', input.closest('td')).click();
  await p.esperar(() => p.llamadasA('PUT', '/api/admin/sla/3').length === 1, 'guardar plazo');
  assert.deepEqual(p.llamadasA('PUT', '/api/admin/sla/3')[0].cuerpo, { diasHabiles: 7 });
  assert.match(p.texto('#contenido'), /aplica a las asignaciones futuras/);
});

test('admin: festivos — agrega uno y desactiva otro', async () => {
  const fs = [{ fecha: '2026-12-08', descripcion: 'Inmaculada Concepción', activo: true }];
  const p = await abrir('admin', { sesion: sesiones.admin, rutas: base({ 'GET /api/admin/festivos': [200, fs],
    'POST /api/admin/festivos': [201, { fecha: '2026-12-25', descripcion: 'Navidad', activo: true }], 'PUT /api/admin/festivos/2026-12-08': [200, { ...fs[0], activo: false }] }) });
  await p.esperar(() => p.$('.tab[data-tab="festivos"]'));
  tab(p, 'festivos');
  await p.esperar(() => p.$$('#contenido tbody tr').length === 1, 'tabla de festivos');
  p.$('#nuevo-festivo-fecha').value = '2026-12-25'; p.$('#nuevo-festivo-descripcion').value = 'Navidad';
  p.enviar(p.$('form[data-accion="nuevo-festivo"]'));
  await p.esperar(() => p.llamadasA('POST', '/api/admin/festivos').length === 1, 'agregar');
  assert.deepEqual(p.llamadasA('POST', '/api/admin/festivos')[0].cuerpo, { fecha: '2026-12-25', descripcion: 'Navidad' });
  await p.esperar(() => p.$$('#contenido tbody tr').length === 1);
  boton(p, 'Desactivar', p.$$('#contenido tbody tr')[0]).click();
  await p.esperar(() => p.llamadasA('PUT', '/api/admin/festivos/2026-12-08').length === 1, 'desactivar');
  assert.deepEqual(p.llamadasA('PUT', '/api/admin/festivos/2026-12-08')[0].cuerpo, { activo: false });
});

test('admin: sin festivos cargados lo explica en pantalla', async () => {
  const p = await abrir('admin', { sesion: sesiones.admin, rutas: base({ 'GET /api/admin/festivos': [200, []] }) });
  await p.esperar(() => p.$('.tab[data-tab="festivos"]'));
  tab(p, 'festivos');
  await p.esperar(() => /solo se excluyen sábados y domingos/.test(p.texto('#contenido')), 'mensaje vacío');
});
