#!/usr/bin/env python3
"""Comprueba que api.js y los controladores Java coinciden (rutas y campos de los DTO).
Uso:  python3 frontend-tests/contrato.py        (desde la raíz del proyecto)"""
import re, pathlib, json, subprocess, sys

raiz = pathlib.Path(__file__).resolve().parent.parent
java = raiz / 'src/main/java/com/pqrs/api'
static = raiz / 'src/main/resources/static/js'

# ---------- 1) rutas del backend ----------
backend = set()
for f in java.glob('*Controller.java'):
    s = f.read_text(encoding='utf-8')
    base = re.search(r'@RequestMapping\("([^"]+)"\)', s).group(1)
    for m in re.finditer(r'@(Get|Post|Put)Mapping\((?:value\s*=\s*)?"?([^")]*)"?[,)]', s):
        backend.add((m.group(1).upper(), re.sub(r'\{[^}]+\}', '{}', base + m.group(2))))
    for m in re.finditer(r'@(Get|Post|Put)Mapping\s*(?=\n|public)', s):   # sin ruta propia
        backend.add((m.group(1).upper(), re.sub(r'\{[^}]+\}', '{}', base)))

# ---------- 2) rutas que usa el frontend ----------
api = (static / 'services/api.js').read_text(encoding='utf-8')
frontend = set()
for m in re.finditer(r"(post|put)\(\s*[`']([^`']+)[`']", api):
    frontend.add((m.group(1).upper(), '/api' + re.sub(r'\$\{[^}]+\}', '{}', m.group(2))))
for m in re.finditer(r"pedir\(\s*[`']([^`']+)[`'](?:,\s*\{\s*method:\s*'(\w+)')?", api):
    ruta = re.sub(r'\$\{consulta\([^)]*\)\}|\$\{[^}]*\?[^}]*\}', '', m.group(1))      # quita ?query
    ruta = re.sub(r'\$\{[^}]+\}', '{}', ruta)
    frontend.add(((m.group(2) or 'GET').upper(), '/api' + ruta))
frontend = {(m, p.split('?')[0]) for m, p in frontend if '${' not in p}
frontend.add(('GET', '/api/supervisor/reporte.csv'))          # urlReporteCsv (enlace, no fetch)
frontend.add(('GET', '/api/supervisor/reporte.xlsx'))         # urlReporteXlsx (enlace, no fetch)
frontend.add(('GET', '/api/adjuntos/{}'))                     # urlAdjunto (enlace)

sin_backend = sorted(frontend - backend)
print(f'Rutas del frontend: {len(frontend)} | rutas del backend: {len(backend)}')
print('Frontend llama a rutas que NO existen en el backend:', sin_backend or 'ninguna')
ok = not sin_backend

# ---------- 3) campos de los DTO ----------
dtos = (java / 'dto/Dtos.java').read_text(encoding='utf-8')
records = {m.group(1): [re.split(r'\s+', c.strip())[-1] for c in re.split(r',(?![^<]*>)', m.group(2))]
           for m in re.finditer(r'record (\w+)\(([^)]*)\)', dtos)}

fx = subprocess.run(['node', '-e', '''
import("./frontend-tests/harness.mjs").then(h => console.log(JSON.stringify({
  resumen: Object.keys(h.resumen()), detalle: Object.keys(h.detalle()), sesion: Object.keys(h.sesiones.analista)})))'''],
  cwd=raiz, capture_output=True, text=True)
claves = json.loads(fx.stdout.strip().splitlines()[-1])
for nombre, dto in (('resumen', 'PqrsResumen'), ('detalle', 'PqrsDetalle'), ('sesion', 'SesionResponse')):
    igual = claves[nombre] == records[dto]
    print(f'Datos de prueba "{nombre}" == record {dto}:', 'SÍ' if igual else f'NO\n   frontend: {claves[nombre]}\n   backend : {records[dto]}')
    ok &= igual

# campos de objetos anidados que usa el frontend (se leen como p.campo / a.campo)
anidados = {'AlertaDto': ['id','radicado','tipo','estado','area','responsable','fechaLimite','diasRetraso','vista'],
            'Dashboard': ['total','abiertas','enTiempo','proximasAVencer','vencidas','porcentajeCumplimiento','tiempoPromedioRespuestaDias','alertasSinVer','porEstado','porTipo','porArea'],
            'FilaReporte': ['radicado','tipo','estado','area','responsable','fechaRadicacion','fechaLimite','fechaRespuesta','cumplimiento','diasRetraso'],
            'UsuarioAdmin': ['id','nombre','email','rol','areaId','area','activo'], 'AreaAdmin': ['id','nombre','activa'],
            'SlaItem': ['id','tipo','prioridad','diasHabiles'], 'FestivoItem': ['fecha','descripcion','activo'],
            'ConsultaPublicaResponse': ['radicado','nombre','tipo','estado','fechaRegistro','respuesta'],
            'EventoDto': ['fecha','usuario','rol','accion','detalle'], 'AdjuntoInfo': ['id','nombre','tamanoBytes'],
            'EstadoOpcion': ['valor','etiqueta'], 'ResponsableResumen': ['id','nombre']}
for dto, usados in anidados.items():
    faltan = [c for c in usados if c not in records[dto]]
    print(f'Campos que lee el frontend de {dto}:', 'todos existen' if not faltan else f'NO EXISTEN {faltan}')
    ok &= not faltan
sys.exit(0 if ok else 1)
