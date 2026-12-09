# obdnex: plan de la app de análisis OBD

App Android (Google Play) centrada **solo en diagnóstico OBD de coches**. Sin anuncios, sin pagos y sin cuentas. Datos anónimos opcionales. Enlace a acpdk.com y su newsletter. Idioma base inglés y preparada para traducir.

## 1. Qué se reutiliza

| Origen | Qué se lleva | Qué no |
|---|---|---|
| `obd2/obd` | `Elm327`, `isoTp`, `Diagnostics` (DTC, VIN, readiness), `Monitors` (modo 06), `Faults`, `FaultCatalog`, `Pid`/`Sensor`, `Role`, `Vin`, `Health`, `learn/Steady` (filtro de picos) | `Bus` (CAN pasivo) se queda para más adelante |
| `obd2/transport` | Bluetooth clásico, BLE, Wi-Fi y USB (`usb-serial-for-android`) | — |
| `obd2/assets` | `sensors.json`, `vehicles/` (420 catálogos), `vin.json` + `vin/`, `faults.jsonl` (9.533 códigos) | `can.json` |
| `obd2/tools/sim` | Simulador ELM/coche para probar sin vehículo y en CI | Recorridos de Race |
| `diseños/savia` | `SaviaTheme.kt` y `SaviaComponentes.kt` (claro, oscuro y negro OLED, tokens, WCAG AA) | Demo |
| Descartado | Race, Drive/Coach, mapas, rutas, costes, sincronización, MET Norway, GPS | — |

**Aviso:** `obd2` pide la ubicación como obligatoria y tiene unos 114 textos escritos en el código. La nueva app **no debe pedir la ubicación** (BLE con `neverForLocation`) y **ningún texto va en el código**.

## 2. Arquitectura

```
obdnex/
├─ core/        Kotlin puro: ELM327, protocolos, PIDs, DTC, VIN, reglas de diagnóstico (con tests y sin Android)
├─ data/        Room: perfiles, sesiones, lecturas
├─ transport/   BT clásico · BLE · Wi-Fi · USB
├─ app/         Compose + Savia, navegación, ViewModels
└─ tools/       sim (copiado de obd2), conversores de datos
```

- Kotlin 2.4, Compose, Material 3, Room y kotlinx.serialization. `minSdk` 26 para llegar a más móviles de taller (obd2 usa 31).
- `core` en Kotlin puro: deja abierto un iOS futuro con KMP, igual que Savia.

## 3. Funciones

| Pantalla | Contenido |
|---|---|
| **Home** | Estado del adaptador y botón Connect. Perfil activo o "No profile". Accesos: Quick scan, Full scan, Live, Code lookup |
| **Quick scan** (~10 s) | MIL, número de DTC (almacenados y pendientes), readiness y tensión de batería. Veredicto verde, ámbar o rojo, siempre con icono y texto |
| **Full scan** | Todas las ECU que respondan (motor, caja, ABS, airbag… según soporte): modo 03/07/0A, readiness, monitores de modo 06 con límites, VIN y CALID/CVN (modo 09), lista de PIDs soportados. Informe exportable a PDF y compartible |
| **Freeze frame** | Modo 02 por cada DTC: la foto de los sensores en el momento del fallo |
| **Live: Cards** | Tarjetas reordenables (RPM, refrigerante, trims, O2, MAF, carga, avance…) con mínimo y máximo |
| **Live: Charts** | 1 a 4 gráficas superpuestas, pausar y desplazar, exportar a CSV |
| **Vehicle info** | VIN decodificado (marca, país, año), protocolo, ECU, calibraciones, tipo de combustible |
| **Drive tests** | Pruebas guiadas en marcha (abajo) |
| **Code lookup** | Buscador sin conexión por código o palabras del título (en memoria, sobre el catálogo JSONL de la app). La ficha muestra descripción, causas, síntomas y reparación |
| **Clear codes** | Modo 04, con doble confirmación y un aviso de que también borra la readiness |

### Pruebas en marcha (guiadas, la app no se toca conduciendo)
1. **Sondas O2 / catalizador:** conmutación de la sonda delantera y amplitud de la trasera.
2. **Mezcla (fuel trims):** STFT+LTFT a ralentí frente a 2.500 rpm, para separar una entrada de aire (falsa) de un problema de MAF o de inyección.
3. **Termostato:** curva de calentamiento del refrigerante y estabilidad en carretera.
4. **MAF:** g/s frente a cilindrada y rpm a plena carga.
5. **Batería y carga:** tensión al arrancar, a ralentí y con consumos.
6. **Fallos de encendido:** contadores por cilindro (modo 06) durante el recorrido.

Cada prueba devuelve: ✓ OK / ⚠ revisar / ✗ posible avería + la explicación + los datos grabados.

## 4. Perfiles (opcionales)

- Campos: name, make, model, year, engine/fuel, VIN (se rellena solo al conectar).
- **Sin perfil:** todo funciona y las sesiones quedan en "Unsaved". Se pueden asignar luego a un perfil.
- Con perfil, cada análisis queda guardado (scan, freeze frame, prueba, grabación en vivo) en un historial por vehículo, con comparación entre dos análisis: "códigos nuevos, desaparecidos, readiness".
- Copia de seguridad local en JSON (exportar e importar). Sin nube.

## 5. Traducción

- Todo texto en `strings.xml` / `plurals`, desde el primer commit. Lint `HardcodedText` como **error**.
- Códigos de avería: la tabla `fault_text(code, locale, title, description)` usa `en` cuando falta el idioma pedido.
- Unidades (métricas o imperiales) independientes del idioma.
- Preparado para Weblate o Crowdin (gratis para proyectos abiertos), y se puede citar en GitHub Sponsors como forma de colaborar.

## 6. Google Play, GitHub Sponsors y legal

- Sin anuncios, sin compras y sin SDK de terceros. INTERNET solo para el envío anónimo opcional (ver 6b).
- Permisos: Bluetooth (sin ubicación), USB y Wi-Fi local. Pedirlos al conectar, no al arrancar.
- GitHub Sponsors: una fila discreta en *About* y una tarjeta tras un Full scan guardado, nunca bloqueante. Abre el navegador (enlace externo, permitido por la política al no ser un pago dentro de la app).
- Licencias: `sensors.json`, `vehicles/` y `vin.json` son **CC BY-SA 4.0** (atribución y misma licencia en esos datos), `faults` es CC0 y Barlow OFL. Pantalla *Open-source licenses*.
- Aviso: "Not a substitute for a professional mechanic", visible antes de borrar códigos.
- Target SDK al día, AAB firmado, página de privacidad (obligatoria aunque no se recoja nada).

## 6b. Privacidad, datos anónimos y normativa

**Principio:** privacidad desde el diseño. La app envía **solo datos anónimos**, y únicamente si el usuario lo activa. Lo personal (perfiles, VIN, historial) nunca sale del móvil.

**Qué se envía** (para mejorar la detección de averías):
- Marca, modelo, año, motor y combustible, sin el VIN.
- DTC con su freeze frame, resultados de readiness y modo 06, y resultados de las pruebas en marcha con sus curvas.
- PIDs soportados, protocolo y versión del adaptador. Versión de la app.
- Fechas reducidas al mes y valores redondeados.

**Qué nunca se envía:** VIN, nombre de perfil, GPS, IP (no se guarda en el servidor), ID del dispositivo o de publicidad, cuenta ni contactos. Cada envío lleva un ID aleatorio nuevo, de modo que no se pueden enlazar dos envíos.

| Ley | Cómo se cumple |
|---|---|
| GDPR, UK GDPR, Suiza nFADP + ePrivacy art. 5.3 | **Opt-in**, apagado por defecto (ePrivacy exige consentimiento para leer y enviar datos del dispositivo que no son necesarios). Pantalla clara al primer arranque, revocable en Settings. Datos anonimizados antes de salir: así quedan fuera del GDPR, aunque igualmente se documenta una evaluación de impacto (EIPD) |
| EE. UU.: CCPA/CPRA (datos desidentificados), leyes estatales, COPPA | Compromiso público de no reidentificar. Sin venta ni cesión. Público 18+ |
| Brasil LGPD, Canadá + Quebec Ley 25, Japón APPI, Corea PIPA, India DPDP, Australia, Turquía KVKK, Sudáfrica POPIA, Rusia 152-FZ | Los datos anónimos no son datos personales en ninguna de ellas, así que no aplican la localización ni las transferencias internacionales. Mismo opt-in en todos los países |
| UE DSA (Play) | "Non-trader" mientras no haya ingresos dentro de la app |

**Medidas técnicas:**
- Anonimización **en el móvil**, antes de enviar, y TLS. Servidor en la UE (se puede reutilizar `obd2-server`), con los registros de IP desactivados.
- Ver qué se ha enviado: un "Shared data" muestra el último lote tal cual sale.
- Los datos solo se publican agregados (por ejemplo, "% de averías por modelo") y con un mínimo de casos (k ≥ 10) antes de mostrar nada.
- Copia automática de Android desactivada. Exportar a PDF, CSV o JSON solo cuando lo pida el usuario.
- Política de privacidad pública, con Data safety en: "App info & performance / Diagnostics, optional, not linked to identity, encrypted in transit, cannot be deleted (anonymous)".
- Botón "Delete all data" (local). Lo ya enviado no se puede borrar porque no hay forma de identificarlo, y así se explica.

**Países:** todos los que tienen Google Play. Quedan fuera China continental, Corea del Norte, Irán, Siria, Cuba, Crimea y otras regiones sancionadas.

## 7. Fases

| Fase | Entregable |
|---|---|
| **0. Base** (1 sem) | Proyecto multimódulo, Savia, i18n, CI con tests de `core` y el simulador |
| **1. Conexión + Quick scan** (2 sem) | Transportes portados, detección automática del protocolo, Quick scan, Vehicle info |
| **2. Full scan + Freeze + Lookup** (2 sem) | Varias ECU, modo 06, freeze frame, buscador sin conexión, borrar códigos, PDF |
| **3. Live** (2 sem) | Tarjetas y gráficas a 5–10 Hz con filtro de picos, CSV |
| **4. Perfiles e historial** (1 sem) | Room, sesiones, comparación, copia de seguridad |
| **5. Pruebas en marcha** (2–3 sem) | Las 6 pruebas, validadas con el simulador y luego en coche real |
| **6. Publicación** (1 sem) | Ficha de Play, capturas (generadas por la galería de tests), pruebas internas y cerradas (12 testers × 14 días si la cuenta es personal nueva). Detalle en `PUBLISH_PLAN.md` |

**Total: unas 11–12 semanas.**

## 8. Riesgos

- Adaptadores ELM327 clónicos (v1.5/v2.1 falsos): lista de compatibilidad y reintentos.
- Las ECU que no son de motor necesitan PIDs del fabricante: dejarlo claro en la interfaz ("supported by this vehicle: ✓/✗").
- Validar en coche real cada prueba en marcha antes de darle un veredicto "posible avería".
