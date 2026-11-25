# obdmain-server: plan

Servidor mínimo y único punto de contacto entre las instalaciones de la app. Hace cuatro cosas: **recibir** datos anónimos, **guardarlos**, **mejorar** el conocimiento y **enviar** a todas las apps lo aprendido. Rust, Docker en un VPS y túnel de Cloudflare. Cumple `PLAN.md` §6b: sin cuentas, opt-in, sin VIN ni IP, un ID aleatorio por envío, fechas con solo el mes, servidor en la UE y nada publicado con menos de 10 casos (k ≥ 10).

La IA solo la usa el servidor por dentro, para mejorar el conocimiento. El usuario nunca habla con un LLM y la app no muestra texto generado sin revisar.

## Punto de partida

- La app v1 no tiene nada de red todavía: no hay cliente HTTP ni Room. INTERNET llega solo desde `transport`, por los adaptadores Wi-Fi.
- Los modelos para armar los envíos ya están en `core`: `QuickScan`, `FullScan`, `TroubleCode`, `FreezeFrame`, `MonitorTest`, `EngineStatus` y `VehicleInfo`.
- De `obd2-server` solo se copian piezas pequeñas: axum + sqlx, `limit.rs`, la cabecera `CF-Connecting-IP` y `deploy/cloudflared.yml`. Nada de cuentas, pagos ni comunidad.
- **Lo que falta:** la app enviaría síntomas pero nunca qué avería eran. Sin saber qué arregló cada caso no se puede aprender la causa. Ese dato es la base de todo lo demás.

## Flujo

```
app ──POST /v1/reports──▶ server (Rust) ──▶ Postgres
                                              │
            cada día: estadística en SQL ─────┤
            cada semana: trainer (Python) ────┤  ← LLM por lotes, solo sobre agregados
                                              ▼
                              candidato de knowledge
                                              │
                     puerta: métricas + límites + revisión humana
                                              ▼
app ◀──GET /v1/knowledge── server (ETag, caché en Cloudflare)
```

## API: solo dos rutas

| Método | Ruta | Qué hace |
|---|---|---|
| POST | `/v1/reports` | Lote anónimo en JSON gzip, de hasta 256 KB, con `schema` versionado. El servidor lo revisa otra vez: descarta lo que parezca un VIN, redondea y guarda solo el mes. Responde 202. El `id` UUID es la clave, así que reenviar no duplica |
| GET | `/v1/knowledge` | El paquete de conocimiento publicado. Con `If-None-Match` responde 304 si no hay cambios. La app lo pide una vez al día |

`/health` queda solo dentro de la red de Docker, para el healthcheck.

## Qué envía la app

Tres tipos de registro, todos anónimos y sin forma de enlazarse entre sí:

| Tipo | Contenido |
|---|---|
| `scan` | Grupo del vehículo (marca, modelo, rango de años, motor, combustible), DTC, freeze frame, readiness, modo 06, PIDs soportados, protocolo y adaptador |
| `test` | Una prueba en marcha: veredicto, curvas reducidas y condiciones (rpm, carga y temperatura por tramos) |
| `case` | **El que hace aprender.** La app une "antes" y "después" en local, con su historial, y envía un único registro: síntomas + reparación (de una lista cerrada) + resultado (`fixed`, `returned` o `unknown`) + tendencias del modo 06 calculadas en el móvil |

Para conseguir los `case`:

- **Explícito:** cuando un código desaparece entre dos escaneos, la app pregunta "¿Qué lo arregló?". El usuario elige un componente y una acción de la lista cerrada, o "no sé". No hay texto libre, para que no se cuele nada personal.
- **Implícito:** si un código se borró y no vuelve en 3 escaneos o 30 días, el caso cuenta como `fixed`. Si vuelve, como `returned`, y esa reparación anota un fallo.

## Datos

- `reports`: `id uuid`, `kind`, `month date`, `schema int`, columnas del grupo y `body jsonb`.
- `ontology`: componentes, sistemas y acciones de reparación con un ID estable. Es la lista cerrada que usa la app, y se construye con ayuda del LLM (ver abajo).
- `knowledge`: `version`, `state` (`candidate`, `published` o `rejected`), `metrics jsonb` y `bundle bytea`.

## Mejora en tres capas

Todas agrupan por vehículo de forma jerárquica (modelo → marca y motor → combustible → global) y usan el grupo más concreto que llegue a k ≥ 10.

### 1. Estadística en SQL (cada día, dentro del servidor Rust)

- **Rangos normales según el régimen de marcha:** percentiles 5, 50 y 95, más mediana y MAD, de cada sensor por grupo y por tramo de rpm, carga y temperatura. Un trim del +8 % es normal a plena carga y raro a ralentí. Sirve para avisar de valores raros en Live, en el freeze frame y en las pruebas antes de que salte un código.
- **Códigos que aparecen juntos:** reglas de asociación por soporte y lift (por ejemplo, P0171 + P0174 con trims altos en los dos bancos apunta a una entrada de aire).
- **Modo 06:** distribución del margen hasta el límite de cada test, por grupo.
- **Compatibilidad:** PIDs que responden de verdad, protocolo y adaptadores que fallan. Sirve para acelerar el Full scan y avisar de clónicos.

### 2. Aprendizaje (cada semana, contenedor `trainer` en Python)

- **Clasificar causas.** Es el núcleo y responde "con estos síntomas en este modelo, ¿qué suele ser?".
  - **v1, desde el primer día:** Bayes jerárquico (Dirichlet-multinomial con contracción entre niveles). El punto de partida son las causas de `faults.jsonl` ya pasadas a la ontología, y se actualiza con los `case` `fixed`. Con pocos datos se parece al catálogo y, a medida que llegan reparaciones confirmadas, se ajusta al modelo concreto.
  - **v2, con más de 5.000 `case`:** LightGBM de ranking con más señales (códigos, freeze frame, desviación respecto al rango normal, margen y tendencia del modo 06, veredictos de las pruebas). Probabilidades calibradas (isotonic) y exportado como árboles en JSON que evalúa `core`, sin librerías de ML en el móvil.
- **Umbrales de las pruebas en marcha:** cuantiles de cada grupo, ajustados con los `case` (qué valor de la prueba tenían los coches que luego necesitaron reparación). Nunca se alejan más de un ±25 % de los valores de la app.
- **Avisos tempranos en el modo 06:** regresión logística de "este test acaba fallando" según margen y tendencia. La tendencia la calcula la app en local, así que no hace falta enlazar envíos.
- **Detección de envíos basura:** Isolation Forest sobre los `scan` para descartar simuladores, adaptadores rotos y abuso antes de entrenar.

### 3. LLM (por lotes, solo para el servidor, nunca para el usuario)

Recibe catálogos y agregados, nunca un envío en bruto. Todo lo que produce entra como propuesta en una cola de revisión humana. Sin aprobación no llega a `knowledge`.

1. **Construir la ontología:** pasar las causas, síntomas y reparaciones de texto libre de `faults.jsonl` (9.533 códigos) a ID estables de componente, sistema y acción, y unir los sinónimos. Sin esto, ni la lista de "¿Qué lo arregló?" ni el Bayes tienen etiquetas consistentes.
2. **Proponer hipótesis:** cada semana recibe lo que ha cambiado (reglas de asociación nuevas con lift alto, causas que suben o bajan en un modelo, umbrales que se mueven) y redacta posibles explicaciones mecánicas y posibles errores de datos. Ayuda a quien revisa, no decide.
3. **Revisar la coherencia del candidato:** busca cosas físicamente absurdas, como una sonda O2 como causa de un código de ABS, antes de que llegue a revisión humana. Se suma a las comprobaciones deterministas.
4. **Traducir** el catálogo y la ontología a los idiomas de la app, con revisión de una persona nativa.

Proveedor: la API de DeepSeek con `deepseek-flash` (DeepSeek-V4.1-Flash), sin razonamiento para la ontología y con razonamiento para la revisión. Fuera de hora punta cuesta 0,15 $ por millón de tokens de entrada y 0,60 $ de salida; la ontología entera ronda 1 millón de tokens de entrada.

## Puerta de publicación

Un candidato solo pasa a `published` si cumple todo esto:

- **Métricas en datos apartados (holdout por mes):** la reparación confirmada está entre las 3 primeras causas al menos tan a menudo como en la versión publicada, y la calibración (Brier) no empeora.
- **k ≥ 10** en cada valor publicado.
- **Cambios acotados:** ningún umbral se mueve más de un 10 % por semana.
- **Revisión humana** de todo lo que viene del LLM y de cualquier regla nueva.
- **Vuelta atrás:** `knowledge` guarda las versiones anteriores y se vuelve a una con un solo comando.

**Métrica principal:** el porcentaje de `case` en los que la primera reparación sugerida era la buena (`fixed` sin `returned`).

## Privacidad y abuso

- La IP solo se usa en memoria para limitar peticiones. Nunca se guarda ni sale en los logs.
- Límites de tamaño y de envíos por minuto.
- Los envíos que se salen de lo físicamente posible, o que marca el Isolation Forest, se descartan antes de entrenar.
- `trainer` entra con un rol de solo lectura y solo puede escribir candidatos en `knowledge`.
- Regla WAF que exime `/v1/` de los desafíos anti-bot.

## Despliegue (`compose.yml`)

- `server`: build multietapa con musl e imagen distroless de unos 15 MB.
- `postgres`: con volumen propio.
- `trainer`: Python con polars, lightgbm y scikit-learn. Lo lanza un cron semanal con `docker compose run --rm` y no queda corriendo.
- `cloudflared`: `tunnel run` con `TUNNEL_TOKEN`.
- Red interna y ningún puerto publicado. En el firewall solo queda abierto SSH.
- `pg_dump` diario cifrado y guardado fuera del VPS.
- CI/CD: GitHub Actions corre los tests, publica las imágenes en GHCR y despliega por SSH con `docker compose pull && up -d`.

## En la app

- Pantalla de consentimiento opt-in y su ajuste en Settings.
- "¿Qué lo arregló?" cuando un código desaparece, con la lista cerrada de la ontología. Los `case` se arman en local.
- Cola de envíos pendientes en Room y subida con WorkManager, con reintentos.
- Descarga diaria de `knowledge`. `core` evalúa tablas y árboles sin ML en el móvil, y sin paquete usa sus valores incluidos.
- Las causas se muestran con el número de casos ("bobina, 46 %, 212 casos").
- Pantalla "Shared data" que muestra el último lote tal cual sale.
- Contrato compartido en `docs/api.md`, con JSON de ejemplo que se comprueban en ambos lados.

## Fases (unas 5 semanas)

1. Esqueleto, compose y túnel funcionando (2 días).
2. `/v1/reports` con los tres tipos de registro, validación, tests e ingesta (3 días).
3. Ontología con el LLM y revisión humana (4 días).
4. Integración en la app: envío, "¿Qué lo arregló?", `case` locales y aplicación del conocimiento (1,5 semanas).
5. Estadística en SQL, Bayes v1, puerta de publicación y `/v1/knowledge` (1 semana).
6. Umbrales, avisos del modo 06 y filtro de basura (3 días).
7. Endurecimiento: backups, alertas, prueba de carga y política de privacidad (2 días).
8. Más adelante: LightGBM v2 cuando haya más de 5.000 `case`, y las hipótesis semanales del LLM.

## Referencias

- Revisión de ML con datos OBD-II: [MDPI Sensors 2025](https://www.mdpi.com/1424-8220/25/13/4057)
- Detección de anomalías en instantáneas OBD con explicación SHAP: [KIT 2024](https://publikationen.bibliothek.kit.edu/1000190625/175065252)
- Reparación eficaz a partir de reparaciones de campo: [US11151808B2](https://patents.google.com/patent/US11151808)
- Grafo de conocimiento de averías de automoción con LLM: [MDPI Electronics 2025](https://www.mdpi.com/2079-9292/14/21/4180)
- Extracción de conocimiento guiada por ontología con LLM: [arXiv 2510.15428](https://arxiv.org/abs/2510.15428v1)
- Línea base por grupo de vehículos y régimen de marcha: [US11914358](https://image-ppubs.uspto.gov/dirsearch-public/print/downloadPdf/11914358)
