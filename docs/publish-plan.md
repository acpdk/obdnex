# ObdNex: plan de publicación en Google Play

Desarrolla la fase 6 de `docs/plan.md` y la fase 7 de [el plan del servidor](https://github.com/acpdk/obdnex-server/blob/main/docs/plan.md). El objetivo es pasar del repo actual a la app en producción en Google Play, con el servidor funcionando y todo lo legal en orden. El cambio de nombre (display name, propiedades de Gradle `obdnex.*`, crate `obdnex-server`) va en su propio PR y aquí solo se da por hecho.

**Duración estimada: unas 4–5 semanas**, de las que 2 son la prueba cerrada obligatoria de 14 días si la cuenta de desarrollador es personal.

## Estado de partida

| Área | Estado |
|---|---|
| App | `versionCode 1`, `versionName 0.1.0`, `minSdk 26`, `targetSdk 37`. Release con R8 y `shrinkResources`. Firma leída de `keystore.properties` (fuera de git) |
| Permisos | Bluetooth clásico y BLE (`BLUETOOTH_SCAN` con `neverForLocation`), USB host, `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_LOCAL_NETWORK`. **Sin ubicación** |
| Privacidad | Envío anónimo opt-in, apagado por defecto. Copia de seguridad de Android desactivada. Pantalla "Shared data". Enlace a la política solo si `obdnex.privacy` está definido |
| Identificador | `com.acpdk.obdnex` (PR del cambio de nombre), sin nada subido a Play. Es permanente desde la primera subida |
| Servidor | Rust + Postgres + Cloudflare Tunnel en `compose.yml`. Usuario y base de datos de Postgres todavía `obdmain` |
| Repo | CI de GitHub Actions falla al instante (probablemente límite de gasto o facturación). 4 PR de Dependabot abiertos. `screenshots/` todavía muestra "OBD Main" |

## 0. Decisiones previas (bloquean lo demás)

| Decisión | Recomendación | Por qué |
|---|---|---|
| ✓ `applicationId` definitivo | **Decidido:** `com.acpdk.obdnex` | Es permanente en Play. El `namespace` y el paquete Kotlin `app.obdmain` pueden seguir como están: no se ven y no tienen por qué coincidir |
| Tipo de cuenta de Play Console | Personal si no hay empresa; organización si ya tienes una con D-U-N-S | Las cuentas personales nuevas necesitan la prueba cerrada de 12 testers × 14 días antes de pedir producción. Las de organización no, pero piden D-U-N-S y más verificación |
| Servidor en la primera versión | Sí, encendido desde la prueba cerrada | Los testers ya generan datos reales y el formulario de Data safety se rellena una vez. Alternativa más simple: v1.0 sin servidor (`obdnex.server` vacío), "no se recogen datos", y el servidor en v1.1 con nueva declaración |
| Botón de GitHub Sponsors en la build de Play | No en la v1.0 (`obdnex.sponsors` vacío). Dejar solo el enlace a acpdk.com y la lista de Supporters | La política de pagos de Play puede ver un botón de apoyo económico dentro de la app como pago fuera de Google Play Billing. La config ya permite quitarlo sin tocar código |
| Estado DSA (UE) | "Non-trader" mientras no haya ingresos; revisar si GitHub Sponsors se considera actividad comercial | Play lo pide para publicar en la UE. Si eres "trader", se muestran públicamente dirección, teléfono y correo |
| ✓ Dominio, web y contacto | **Decidido:** `obdnex.com` (pendiente de comprar). Política en `https://obdnex.com/privacy`, términos en `https://obdnex.com/terms`, contacto `obdnex@acpdk.com`. Web y textos legales en inglés, con los mismos datos del responsable que acpdk.com. Para el API se propone `api.obdnex.com` | La URL del servidor y la de la política quedan compiladas en la app; cambiarlas luego obliga a otra versión. **Comprar el dominio es el primer paso pendiente** |

## 1. Dejar el repo listo

1. Fusionar el PR del cambio de nombre y regenerar `screenshots/` con el comando del README (ya con "ObdNex").
2. Arreglar GitHub Actions: revisar en *Settings → Billing and plans* el límite de gasto o el método de pago. Si el repo es privado, los minutos gratis son limitados; hacerlo público los quita.
3. Con el CI en verde, revisar y fusionar los 4 PR de Dependabot uno a uno.
4. Renombrar en `server/compose.yml` el usuario y la base de datos de Postgres a `obdnex`. El servidor aún no está desplegado, así que basta con cambiar el nombre; no hay volumen que migrar.
5. Añadir al CI un job que construya `:app:bundleRelease` sin firmar y corra `:app:lintRelease`, para que R8 y las reglas de minificación se comprueben en cada PR.

## 2. Build de release y firma

1. **Clave de subida (upload key):** generar un keystore nuevo con `keytool -genkeypair -v -keystore obdnex-upload.jks -keyalg RSA -keysize 4096 -validity 10000 -alias upload`. Guardar el `.jks` y las contraseñas en un gestor de contraseñas y en una copia cifrada fuera del portátil.
2. **Play App Signing** (obligatorio en apps nuevas): Google guarda la clave de firma de la app y tú solo firmas con la de subida. Si pierdes la de subida, se puede restablecer desde soporte; la de la app nunca sale de Google.
3. Crear `keystore.properties` en local y comprobar que `./gradlew :app:bundleRelease` produce un AAB firmado.
4. **Probar el release minificado**, no solo el debug: conexión con el simulador (`tools/sim`), Quick y Full scan, Live, PDF, CSV, exportar e importar copia, envío anónimo y descarga de `knowledge`. Lo que más suele romper R8 es `kotlinx.serialization` y Room; añadir reglas `-keep` si algo falla.
5. Versionado: `versionCode` sube de 1 en 1 en cada subida a cualquier pista; `versionName` 1.0.0 para producción y `1.0.0-rcN` o similar en las pruebas.
6. Comprobar con el analizador de APK de Android Studio que no hay librerías nativas. Si hubiera alguna, tiene que estar alineada a páginas de 16 KB.
7. Más adelante (opcional): firmar y subir desde CI con la clave en Secrets y la API de Play (Gradle Play Publisher o `fastlane supply`). Para la v1.0 basta con subir a mano.

## 3. Legal y privacidad

### Política de privacidad (obligatoria)

Página web pública en `https://obdnex.com/privacy`, en inglés, en HTML (no PDF), sin bloqueo por país, con el mismo nombre de desarrollador que la ficha de Play y los mismos datos del responsable que acpdk.com. Se enlaza en Play Console y dentro de la app (`-Pobdnex.privacy=https://obdnex.com/privacy`). Los términos de uso van en `https://obdnex.com/terms`. Debe cubrir, en lenguaje claro y basándose en `PLAN.md` §6b:

- **Quién responde:** los mismos datos que acpdk.com y el correo `obdnex@acpdk.com` (`obdnex.contact`).
- **Permisos y para qué:**
  - Bluetooth y Bluetooth LE: solo para encontrar y conectar el adaptador OBD. La búsqueda se declara como `neverForLocation`, así que la app **no obtiene la ubicación**.
  - Red local y Wi-Fi: para adaptadores Wi-Fi.
  - USB: para adaptadores por cable.
  - Internet: solo para el envío anónimo opcional y la descarga diaria del paquete de conocimiento.
- **Qué se queda en el móvil:** perfiles, VIN, historial, informes. Sin copia en la nube y fuera de la copia de seguridad de Android.
- **Qué se envía, solo con opt-in:** grupo del vehículo sin VIN, códigos, lecturas redondeadas, resultados de pruebas, reparaciones de la lista cerrada, y los 8 primeros caracteres del VIN (tipo de vehículo, no el coche concreto) en los registros `type`. Fechas reducidas al mes. Un ID aleatorio por envío.
- **Qué nunca se envía:** VIN completo, nombre de perfil, ubicación, ID de dispositivo o de publicidad, cuentas, contactos.
- **IP:** Cloudflare la recibe como intermediario técnico y el servidor solo la usa en memoria para limitar peticiones; no se guarda. Aclarar que la descarga diaria de `knowledge` también ocurre sin opt-in (o hacer que no ocurra; ver "Pendientes en la app").
- **Proveedores:** Cloudflare (túnel y caché), el VPS en la UE y el proveedor del modelo de lenguaje, que **solo recibe el catálogo de averías y datos agregados**, nunca envíos individuales.
- **Conservación:** 60 meses (`RETENTION_MONTHS` del servidor) y publicación solo con k ≥ 10. Desde el consentimiento v2 los datos también se usan, solo dentro del servicio, para entrenar modelos de diagnóstico y hacer estadísticas.
- **Derechos:** desactivar el envío en cualquier momento, borrar los datos locales con "Delete all data", y por qué lo ya enviado no se puede borrar (no se puede identificar).
- **Edad:** público 18+.

La versión de referencia es la inglesa. Las traducciones son opcionales y, si se añaden, deben indicar que en caso de duda prevalece el inglés.

### Otros textos

- Aviso de responsabilidad en la ficha y en la app: "Not a substitute for a professional mechanic", y no manipular el móvil conduciendo durante las pruebas en marcha.
- Atribuciones de licencias (CC BY-SA 4.0, CC0, OFL) ya en la pantalla de licencias; revisar que estén completas en la build de release (R8 no debe eliminar los assets de `NOTICE.md`).
- No usar logotipos ni marcas de fabricantes en icono, gráfico o capturas.

## 4. Servidor en producción

Siguiendo `server/README.md`, con lo que falta para producción:

1. VPS en la UE (por ejemplo Hetzner o OVH), solo SSH abierto, con usuario sin root y actualizaciones automáticas.
2. Dominio y túnel de Cloudflare: hostname público con ruta `^/v1/` → `http://server:8080`, regla WAF que salta los desafíos anti-bot en `/v1/`, regla de caché para `/v1/knowledge`. Desactivar en Cloudflare cualquier log que guarde IP más allá de lo técnico.
3. `.env` con `POSTGRES_PASSWORD`, `TUNNEL_TOKEN` y, si se usa, `DEEPSEEK_API_KEY`. Fuera de git y con permisos 600.
4. `pg_dump` diario cifrado (por ejemplo con `age`) a un almacenamiento fuera del VPS, y **una restauración de prueba** antes del lanzamiento.
5. Monitorización mínima: comprobación externa de `/v1/knowledge` cada 5 minutos (Uptime Kuma, Better Stack o similar) con aviso por correo, y alerta de disco.
6. Ejecutar la ontología con el LLM y aprobar los componentes, para que "What fixed it?" tenga lista en la primera versión.
7. Prueba de carga sencilla de `POST /v1/reports` (por ejemplo con `oha`) para validar el límite por IP y el tamaño de lote.
8. Compilar la app de release con `-Pobdnex.server=https://api.obdnex.com -Pobdnex.contact=obdnex@acpdk.com -Pobdnex.privacy=https://obdnex.com/privacy` y comprobar un envío real de extremo a extremo.

## 5. Play Console: cuenta y app

1. Crear la cuenta de desarrollador (pago único de 25 $), verificar identidad y, si es personal, el teléfono. Tarda de horas a días: hacerlo al principio.
2. Crear la app: nombre "ObdNex", idioma por defecto inglés (en-US), app gratuita, sin anuncios.
3. Rellenar *App content*:

| Sección | Respuesta |
|---|---|
| Privacy policy | `https://obdnex.com/privacy` |
| Ads | No contiene anuncios |
| App access | Todo accesible sin cuenta. Añadir una nota para revisión: sin adaptador OBD solo se ven Code lookup, perfiles e historial; indicar que existe un simulador si lo piden |
| Content rating (IARC) | Cuestionario: utilidad, sin contenido sensible. Saldrá PEGI 3 / Everyone |
| Target audience | 18+ (evita los requisitos de Families) |
| News app / Government / Financial features / Health | No |
| Data safety | Ver tabla abajo |
| Advertising ID | No se usa |

### Data safety (con el servidor activo)

| Pregunta | Respuesta |
|---|---|
| ¿Recoge o comparte datos de usuario? | Sí, recoge |
| ¿Cifrado en tránsito? | Sí (HTTPS a través de Cloudflare) |
| ¿El usuario puede pedir que se borren? | No aplica a datos anónimos: explicar en la política que lo enviado no se puede vincular a nadie. Los datos locales se borran con "Delete all data" |
| Tipo de dato | *App info and performance → Other app performance data* (diagnóstico del vehículo). Valorar *Device or other IDs* = No, porque el ID es aleatorio por envío |
| Uso | Funcionalidad de la app y analítica (mejorar el diagnóstico) |
| ¿Opcional? | Sí, el usuario puede elegir |
| ¿Compartido con terceros? | No. Cloudflare y el VPS son proveedores de servicio, que Google excluye de "compartir" |

Si se publica la v1.0 sin servidor, todo es "No se recogen datos". La declaración tiene que coincidir con lo que hace la build subida; Google la contrasta con el comportamiento real.

### Permisos

No hay permisos que requieran formulario propio (ubicación, SMS, accesibilidad, servicio en primer plano). La declaración de `neverForLocation` evita la ubicación en Android 12+. En Android 8–11 el escaneo BLE sí exige ubicación al sistema: comprobar que la app no la pide y, si el escaneo BLE no funciona sin ella en esas versiones, decidir entre dejar solo Bluetooth clásico ahí o pedir la ubicación con aviso destacado (complica la política; no recomendado).

## 6. Ficha de Play

| Recurso | Requisito | Origen |
|---|---|---|
| Nombre | ≤ 30 caracteres | "ObdNex", o "ObdNex: OBD2 car diagnostics" si cabe |
| Descripción breve | ≤ 80 caracteres | Nueva |
| Descripción completa | ≤ 4.000 caracteres, sin palabras clave repetidas ni testimonios | Basada en la tabla de funciones de `PLAN.md` §3, con adaptadores compatibles y el aviso de responsabilidad |
| Icono | 512 × 512 PNG de 32 bits | Exportar desde `ic_launcher_foreground.xml` |
| Gráfico destacado | 1024 × 500 PNG o JPG | Nuevo |
| Capturas de teléfono | 2–8, de 320 a 3.840 px, 9:16 | `screenshots/` regeneradas tras el cambio de nombre. Elegir 6–8: Home, Quick scan, Full scan, Live cards, Live charts, Code lookup, Drive test, Settings |
| Capturas de tablet (7" y 10") | Recomendadas | Añadir una configuración de tablet a `Screenshots` de Roborazzi |
| Categoría | Auto & Vehicles | |
| Contacto | `obdnex@acpdk.com`; web `https://obdnex.com` | |
| Fichas traducidas | Opcional | Los 17 idiomas de la app; empezar por es, pt-BR, de, fr, it |

Antes de fijar el nombre, buscar "ObdNex" en Play y en registros de marcas (EUIPO, USPTO) para evitar choques.

## 7. Pruebas en Play

1. **Prueba interna** (hasta 100 testers, sin revisión larga): subir el primer AAB. Sirve para comprobar la firma, el informe previo al lanzamiento (*pre-launch report*, que prueba la app en dispositivos reales de Google) y que no haya avisos de política.
2. **Prueba cerrada** (obligatoria para cuentas personales nuevas): al menos **12 testers con opt-in durante 14 días seguidos**. Comprobar la cifra exacta en Play Console, porque Google la ha cambiado antes.
   - Reclutar 15–20 para tener margen si alguno se sale: talleres, foros de coches, la comunidad de acpdk.com, conocidos con adaptador ELM327.
   - Lista de testers por grupo de Google o lista de correos. Cada tester tiene que aceptar desde el enlace de opt-in y mantener la app instalada.
   - Pedir feedback concreto: modelo de coche, adaptador, qué funcionó y qué no. Google pregunta después cómo se usó la prueba.
   - Subir correcciones a la misma pista durante los 14 días sin reiniciar el contador.
3. **Solicitar acceso a producción** al terminar, con las respuestas sobre la prueba (cuántos testers, qué se cambió con su feedback). La revisión suele tardar unos días.

## 8. Lanzamiento

1. Producción con **despliegue escalonado**: 10 % → 50 % → 100 % en una semana, vigilando Android vitals (ANR y cierres) y las reseñas.
2. Países: todos menos los excluidos en `PLAN.md` §6b.
3. Publicar las primeras versiones de `knowledge` a mano tras revisar el candidato (ver `server/README.md`).
4. Etiquetar en git cada versión subida (`v1.0.0`) y mantener las notas de la versión en todos los idiomas que se puedan.

## 9. Después del lanzamiento

- Revisar cada mes los requisitos de *target API* de Play (normalmente suben cada agosto).
- Responder reseñas, sobre todo las de adaptadores clónicos que no conectan, y ampliar la lista de compatibilidad.
- Reactivar el botón de GitHub Sponsors solo tras confirmar que la política lo permite, o enlazar solo a la página web de apoyo.
- Automatizar la subida desde CI cuando haya cadencia de versiones.

## Pendientes en la app detectados

- La descarga diaria de `knowledge` pasa por red aunque el envío esté apagado. Decidir si se mantiene (explicándolo en la política) o si se pregunta también.
- Confirmar que BLE funciona en Android 8–11 sin pedir ubicación (ver §5, Permisos).
- Capturas de tablet en la galería de Roborazzi.
- Icono de 512 px y gráfico destacado.

## Orden y calendario

| Semana | Trabajo |
|---|---|
| 1 | §0 decisiones pendientes y compra de `obdnex.com`. Crear la cuenta de Play (en paralelo, por la verificación). §1 repo: rename, CI, Dependabot, compose. §2 keystore y release probado |
| 2 | §3 web de obdnex.com con privacidad y términos publicados. §4 servidor desplegado con backups y monitorización. §5 *App content* y Data safety. §6 ficha y recursos. Subida a prueba interna |
| 3–4 | §7 prueba cerrada de 14 días, con correcciones sobre la marcha |
| 5 | Solicitud de producción, revisión de Google y lanzamiento escalonado |

Si la cuenta es de organización, la semana 3–4 se reduce a unos días de prueba interna y el total baja a unas 2–3 semanas.
