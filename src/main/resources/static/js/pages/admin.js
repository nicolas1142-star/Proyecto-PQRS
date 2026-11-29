import { api } from '../services/api.js';
import { protegerPagina, pintarBarra } from '../utils/guard.js';
import { el } from '../utils/dom.js';
import { aviso, mensajeError, opcion, pestanas, pintarErrores, tabla } from '../utils/ui.js';
import { validarClave } from '../utils/validators.js';

pintarBarra();
if (protegerPagina(['admin'])) iniciar();

const ROLES = [['analista', 'Analista'], ['responsable', 'Responsable de área'], ['supervisor', 'Supervisor'], ['admin', 'Administrador']];
const NOMBRE_ROL = Object.fromEntries(ROLES);

function iniciar() {
  const contenido = document.getElementById('contenido');
  const msg = document.getElementById('aviso');
  const vistas = { usuarios, areas, sla, festivos };
  let actual = 'usuarios';

  pestanas(document.getElementById('tabs'),
    [['usuarios', 'Usuarios'], ['areas', 'Áreas'], ['sla', 'Plazos (SLA)'], ['festivos', 'Festivos']],
    (id) => { actual = id; aviso(msg, ''); mostrar(); });

  async function mostrar() {
    try { contenido.replaceChildren(...(await vistas[actual]())); } catch (err) { aviso(msg, mensajeError(err)); }
  }
  async function hecho(texto) { aviso(msg, texto, 'ok'); await mostrar(); }
  async function intentar(fn, textoOk) {
    try { await fn(); await hecho(textoOk); } catch (err) { aviso(msg, mensajeError(err)); }
  }

  /** Formulario genérico: campos [{ nombre, etiqueta, tipo, valor, control }] → enviar(valores). */
  function formulario(accion, titulo, campos, boton, enviar, extra = []) {
    const controles = campos.map((c) => ({
      c, input: c.control ?? el('input', { type: c.tipo ?? 'text', value: c.valor ?? '', autocomplete: 'off' }),
    }));
    controles.forEach(({ c, input }) => input.setAttribute('id', `${accion}-${c.nombre}`));
    const f = el('form', { class: 'form-accion', 'data-accion': accion, novalidate: true },
      el('h3', {}, titulo),
      ...controles.flatMap(({ c, input }) => [el('label', { for: `${accion}-${c.nombre}` }, c.etiqueta), input,
        el('span', { class: 'error', 'data-error': c.nombre })]),
      el('span', { class: 'error', 'data-error': 'general', role: 'alert' }),
      el('div', { class: 'fila-acciones' }, el('button', { type: 'submit' }, boton), ...extra));
    f.addEventListener('submit', async (e) => {
      e.preventDefault();
      pintarErrores(f, {});
      try { await enviar(Object.fromEntries(controles.map(({ c, input }) => [c.nombre, input.value]))); }
      catch (err) { pintarErrores(f, Object.keys(err.campos ?? {}).length ? err.campos : { general: err.message }); }
    });
    return f;
  }

  const selectDe = (pares, actualValor, vacio) => el('select', {},
    ...(vacio ? [opcion('', vacio)] : []), ...pares.map(([v, t]) => opcion(v, t, String(v) === String(actualValor))));
  const btn = (texto, onclick, clase = 'btn-secundario') => el('button', { type: 'button', class: `btn-chico ${clase}`, onclick }, texto);

  // ------------------------------------------------------------ USUARIOS
  async function usuarios() {
    const [us, as] = await Promise.all([api.usuarios(), api.areasAdmin()]);
    const areasActivas = as.filter((a) => a.activa).map((a) => [a.id, a.nombre]);
    const editor = el('div', {});

    const abrirEditor = (f) => { editor.replaceChildren(f); f.scrollIntoView?.({ block: 'center' }); };
    const cerrar = btn('Cancelar', () => editor.replaceChildren());

    const editar = (u) => {
      const rol = selectDe(ROLES, u.rol), area = selectDe(areasActivas, u.areaId, 'Sin área');
      abrirEditor(formulario('editar-usuario', `Editar a ${u.nombre}`, [
        { nombre: 'nombre', etiqueta: 'Nombre', valor: u.nombre },
        { nombre: 'rol', etiqueta: 'Rol', control: rol },
        { nombre: 'areaId', etiqueta: 'Área (solo responsables)', control: area },
      ], 'Guardar', (v) => api.actualizarUsuario(u.id, { nombre: v.nombre, rol: v.rol, areaId: v.areaId ? Number(v.areaId) : null })
        .then(() => hecho('Usuario actualizado.')), [cerrar]));
    };

    const clave = (u) => abrirEditor(formulario('clave-usuario', `Nueva contraseña para ${u.nombre}`, [
      { nombre: 'nueva', etiqueta: 'Contraseña temporal', tipo: 'password' },
    ], 'Restablecer', async (v) => {
      const err = validarClave(v.nueva);
      if (err) throw Object.assign(new Error(err), { campos: { nueva: err } });
      await api.restablecerClave(u.id, v.nueva);
      await hecho('Contraseña restablecida.');
    }, [cerrar]));

    const rolNuevo = selectDe(ROLES, 'analista'), areaNueva = selectDe(areasActivas, '', 'Sin área');
    const nuevo = formulario('nuevo-usuario', 'Nuevo usuario', [
      { nombre: 'nombre', etiqueta: 'Nombre' },
      { nombre: 'email', etiqueta: 'Correo', tipo: 'email' },
      { nombre: 'rol', etiqueta: 'Rol', control: rolNuevo },
      { nombre: 'areaId', etiqueta: 'Área (obligatoria para responsables)', control: areaNueva },
      { nombre: 'password', etiqueta: 'Contraseña inicial', tipo: 'password' },
    ], 'Crear usuario', (v) => api.crearUsuario({ nombre: v.nombre, email: v.email, rol: v.rol,
      areaId: v.areaId ? Number(v.areaId) : null, password: v.password }).then(() => hecho('Usuario creado.')));

    return [el('h2', {}, 'Usuarios'),
      el('p', { class: 'panel-ayuda' }, 'Los usuarios no se eliminan: se desactivan para conservar la trazabilidad.'),
      tabla([
        { titulo: 'Nombre', valor: (u) => u.nombre },
        { titulo: 'Correo', valor: (u) => u.email },
        { titulo: 'Rol', valor: (u) => NOMBRE_ROL[u.rol] ?? u.rol },
        { titulo: 'Área', valor: (u) => u.area ?? '—' },
        { titulo: 'Estado', valor: (u) => (u.activo ? 'Activo' : 'Inactivo') },
        { titulo: '', valor: (u) => el('div', { class: 'fila-acciones' },
            btn('Editar', () => editar(u)),
            btn(u.activo ? 'Desactivar' : 'Activar', () => intentar(() => api.actualizarUsuario(u.id, { activo: !u.activo }),
              u.activo ? 'Usuario desactivado.' : 'Usuario activado.'), u.activo ? 'btn-peligro' : 'btn-secundario'),
            btn('Clave', () => clave(u))) },
      ], us), editor, nuevo];
  }

  // ------------------------------------------------------------ ÁREAS
  async function areas() {
    const as = await api.areasAdmin();
    const editor = el('div', {});
    const renombrar = (a) => editor.replaceChildren(formulario('renombrar-area', `Renombrar «${a.nombre}»`, [
      { nombre: 'nombre', etiqueta: 'Nombre', valor: a.nombre }],
      'Guardar', (v) => api.actualizarArea(a.id, { nombre: v.nombre }).then(() => hecho('Área actualizada.')),
      [btn('Cancelar', () => editor.replaceChildren())]));
    return [el('h2', {}, 'Áreas'),
      tabla([
        { titulo: 'Área', valor: (a) => a.nombre },
        { titulo: 'Estado', valor: (a) => (a.activa ? 'Activa' : 'Inactiva') },
        { titulo: '', valor: (a) => el('div', { class: 'fila-acciones' }, btn('Renombrar', () => renombrar(a)),
            btn(a.activa ? 'Desactivar' : 'Activar', () => intentar(() => api.actualizarArea(a.id, { activa: !a.activa }),
              a.activa ? 'Área desactivada.' : 'Área activada.'), a.activa ? 'btn-peligro' : 'btn-secundario')) },
      ], as), editor,
      formulario('nueva-area', 'Nueva área', [{ nombre: 'nombre', etiqueta: 'Nombre' }], 'Crear área',
        (v) => api.crearArea(v.nombre).then(() => hecho('Área creada.')))];
  }

  // ------------------------------------------------------------ PLAZOS
  async function sla() {
    const items = await api.sla();
    return [el('h2', {}, 'Plazos de respuesta (días hábiles)'),
      el('p', { class: 'panel-ayuda' }, 'Un cambio aplica a las asignaciones futuras; las fechas límite ya calculadas no se modifican.'),
      tabla([
        { titulo: 'Tipo', valor: (s) => s.tipo },
        { titulo: 'Prioridad', valor: (s) => s.prioridad },
        { titulo: 'Días hábiles', valor: (s) => {
            const input = el('input', { type: 'number', min: '1', max: '90', value: String(s.diasHabiles),
              'aria-label': `Días ${s.tipo} ${s.prioridad}`, 'data-sla': String(s.id) });
            return el('div', { class: 'fila-acciones' }, input,
              btn('Guardar', () => intentar(() => api.actualizarSla(s.id, Number(input.value)), `Plazo de ${s.tipo} (${s.prioridad}) actualizado.`)));
          } },
      ], items)];
  }

  // ------------------------------------------------------------ FESTIVOS
  async function festivos() {
    const fs = await api.festivos();
    return [el('h2', {}, 'Festivos'),
      el('p', { class: 'panel-ayuda' }, 'Los festivos activos no cuentan como días hábiles en el cálculo de plazos.'),
      tabla([
        { titulo: 'Fecha', valor: (f) => f.fecha },
        { titulo: 'Descripción', valor: (f) => f.descripcion },
        { titulo: 'Estado', valor: (f) => (f.activo ? 'Activo' : 'Inactivo') },
        { titulo: '', valor: (f) => btn(f.activo ? 'Desactivar' : 'Activar',
            () => intentar(() => api.cambiarFestivo(f.fecha, !f.activo), 'Festivo actualizado.'),
            f.activo ? 'btn-peligro' : 'btn-secundario') },
      ], fs, { vacio: 'Aún no hay festivos cargados: solo se excluyen sábados y domingos.' }),
      formulario('nuevo-festivo', 'Agregar festivo', [
        { nombre: 'fecha', etiqueta: 'Fecha', tipo: 'date' },
        { nombre: 'descripcion', etiqueta: 'Descripción' },
      ], 'Agregar', (v) => api.agregarFestivo(v.fecha, v.descripcion).then(() => hecho('Festivo agregado.')))];
  }
}
