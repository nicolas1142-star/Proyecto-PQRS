// Carga una página REAL (HTML + su módulo JS) en jsdom y le conecta una API simulada.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { JSDOM } from 'jsdom';

const STATIC = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../src/main/resources/static');
let contador = 0;

function definir(nombre, valor) {
  Object.defineProperty(globalThis, nombre, { value: valor, configurable: true, writable: true });
}

/**
 * @param pagina  nombre sin extensión (p. ej. 'analista')
 * @param sesion  objeto de sesión (como lo devuelve /api/auth/login) o null
 * @param rutas   { 'METODO /api/ruta': [status, cuerpo] | (llamada) => [status, cuerpo] }
 */
export async function abrir(pagina, { sesion = null, rutas = {} } = {}) {
  const html = fs.readFileSync(path.join(STATIC, `${pagina}.html`), 'utf8').replace(/<script[\s\S]*?<\/script>/g, '');
  const dom = new JSDOM(html, { url: `http://localhost/${pagina}.html`, pretendToBeVisual: true });
  const w = dom.window;
  const llamadas = [];
  const redirecciones = [];
  let impresiones = 0;
  w.print = () => { impresiones++; };

  definir('window', w);
  definir('document', w.document);
  definir('sessionStorage', w.sessionStorage);
  definir('FormData', w.FormData);
  definir('File', w.File);
  definir('location', { set href(v) { redirecciones.push(v); }, get href() { return `http://localhost/${pagina}.html`; } });
  if (sesion) w.sessionStorage.setItem('pqrs_session', JSON.stringify(sesion));

  definir('fetch', async (url, opts = {}) => {
    const metodo = opts.method ?? 'GET';
    const cuerpo = opts.body instanceof w.FormData ? opts.body : opts.body ? JSON.parse(opts.body) : undefined;
    const llamada = { metodo, url, cuerpo };
    llamadas.push(llamada);
    const h = rutas[`${metodo} ${url}`] ?? rutas[`${metodo} ${url.split('?')[0]}`];
    const [status, body] = h ? (typeof h === 'function' ? h(llamada) : h) : [404, { error: `SIN RUTA SIMULADA: ${metodo} ${url}`, campos: {} }];
    return { ok: status >= 200 && status < 300, status, text: async () => (body == null ? '' : JSON.stringify(body)) };
  });

  await import(pathToFileURL(path.join(STATIC, 'js/pages', `${pagina}.js`)).href + `?t=${++contador}`);

  const doc = w.document;
  const api = {
    doc, w, llamadas, redirecciones, impresiones: () => impresiones,
    $: (sel, raiz = doc) => raiz.querySelector(sel),
    $$: (sel, raiz = doc) => [...raiz.querySelectorAll(sel)],
    texto: (sel) => (doc.querySelector(sel)?.textContent ?? '').replace(/\s+/g, ' ').trim(),
    /** Espera (máx. 2 s) a que se cumpla la condición; si no, falla con un mensaje claro. */
    async esperar(cond, mensaje = 'la condición esperada') {
      for (let i = 0; i < 200; i++) {
        try { if (cond()) return; } catch { /* aún no existe */ }
        await new Promise((r) => setTimeout(r, 10));
      }
      throw new Error(`Se agotó la espera de: ${mensaje}`);
    },
    escribir(el, valor) { el.value = valor; el.dispatchEvent(new w.Event('input', { bubbles: true })); },
    elegir(select, valor) { select.value = valor; select.dispatchEvent(new w.Event('change', { bubbles: true })); },
    enviar(form) { form.dispatchEvent(new w.Event('submit', { bubbles: true, cancelable: true })); },
    llamadasA(metodo, prefijo) { return llamadas.filter((c) => c.metodo === metodo && c.url.startsWith(prefijo)); },
  };
  return api;
}

export const sesiones = {
  analista: { id: 3, nombre: 'Ana Analista', email: 'analista@pqrs.com', rol: 'analista', area: null },
  responsable: { id: 4, nombre: 'María López', email: 'responsable1@pqrs.com', rol: 'responsable', area: 'Atención al Cliente' },
  supervisor: { id: 2, nombre: 'Sara Supervisor', email: 'supervisor@pqrs.com', rol: 'supervisor', area: null },
  admin: { id: 1, nombre: 'Admin', email: 'admin@pqrs.com', rol: 'admin', area: null },
};

// ---- datos de ejemplo con la forma EXACTA de los DTOs del backend ----
export function resumen(extra = {}) {
  return { radicado: 'PQRS-2026-000001', tipoOriginal: 'Queja', tipoClasificado: null, estadoCodigo: 'RADICADA', estado: 'Radicada',
    validada: false, prioridad: null, area: null, responsable: null, fechaRadicacion: '2026-11-23T09:30:00', fechaLimite: null, semaforo: null, ...extra };
}
export function detalle(extraResumen = {}, extra = {}) {
  return { resumen: resumen(extraResumen), nombreSolicitante: 'Juan Pérez', emailSolicitante: 'juan@correo.com',
    descripcion: 'El cobro de mi factura llegó duplicado este mes.', adjuntos: [{ id: 7, nombre: 'factura.pdf', tipo: 'application/pdf', tamanoBytes: 20480 }],
    respuesta: null, historial: [{ fecha: '2026-11-23T09:30:00', usuario: 'Juan Pérez', rol: 'CIUDADANO', accion: 'RADICADA', detalle: 'Solicitud radicada con 1 adjunto(s).' }],
    siguientesEstados: [], ...extra };
}
