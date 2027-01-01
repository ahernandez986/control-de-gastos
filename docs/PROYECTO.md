# Control de Gastos: especificación del proyecto

> Documento de entrada para Claude Code. Fecha: 17 de diciembre de 2026.
>
> - **[Decidido]**: aprobado por el dueño del proyecto. No cambiar sin preguntarle.
> - **[Propuesto]**: detalle técnico agregado al escribir este documento. Se puede mejorar; si cambia, documentarlo en un ADR.
> - **[Por validar]**: no está comprobado. Probarlo antes de depender de ello.

## 1. Qué es

App personal que registra automáticamente las compras hechas con **tarjeta de crédito** a partir de las notificaciones de Banamex y Banorte, y muestra el gasto por fecha de corte, incluidos los meses sin intereses (MSI).

**Objetivos**

1. Resolver un problema real: saber cuánto llevo gastado en este corte sin anotar nada.
2. Servir como portafolio público en GitHub para reclutadores.
3. Operar con costo de $0.

**Nombre:** Control de Gastos. Repositorio: `control-de-gastos`. Es un nombre descriptivo; si algún día se publica en tiendas, revisar si conviene agregarle un distintivo. No usar nombres ni logos de los bancos en la marca de la app.

## 2. Alcance

### MVP [Decidido]

- Inicio de sesión solo con Google y modo demo sin cuenta.
- Alta de tarjetas de crédito.
- Captura automática en iPhone mediante Atajos (iOS 27) y captura manual.
- Solo dos tipos de movimiento: **compra** y **devolución**.
- Edición de compras, incluido convertirlas a MSI.
- Gasto por periodo de corte, límite opcional y categorías.
- Un agente de IA, el categorizador, con Gemini gratuito.
- Demo web, para probar la app desde un enlace.

### Versión posterior (v2) [Decidido]

- Login con GitHub; correo y contraseña, con verificación y recuperación.
- Face ID (no funciona en Expo Go).
- **Descartado por costo:** Secure Enclave, App Attest y cifrado por columna, porque requieren compilación nativa o la cuenta de 99 USD. El módulo Swift de esta lista también exige compilación nativa: al abordarlo, revisar este descarte con el dueño.
- Tema oscuro y categorías personalizadas.
- Chat sobre los gastos ("¿cuánto gasté en restaurantes?").
- Transferencias, depósitos y pagos de tarjeta.
- Módulo nativo en Swift (App Intents) y compilación de iOS con GitHub Actions.
- Android con `NotificationListenerService` en Kotlin.

### Fuera de alcance

- Conectarse al banco o pedir sus credenciales.
- Débito, retiros e intereses o comisiones.
- Sustituir el estado de cuenta. La app debe indicar que el total es una estimación.
- Lo que el dueño recortó de las fases 4 a 7 el 26 de diciembre de 2026, con sus razones, en [`ai-team.md`](ai-team.md#alcance-de-las-fases-4-a-8).

## 3. Arquitectura

```mermaid
flowchart LR
  N[Notificación del banco] --> A[Atajos en iPhone]
  A -->|POST con token de captura| API[API Java / Spring Boot]
  API --> DB[(PostgreSQL)]
  API --> P[Parser por banco]
  P -->|no reconoce el texto| R[Por revisar]
  P -->|comercio nuevo| C[Agente categorizador]
  P --> DB
  R --> DB
  C --> DB
  APP[App React Native] <-->|JWT| API
  APP -->|login en navegador| API
  API <-->|OIDC| G[Google]
```

| Parte | Tecnología |
|---|---|
| Backend | Java 25 (LTS), Spring Boot, Spring Security, Spring AI, Flyway |
| App | React Native, Expo, TypeScript |
| Base de datos | PostgreSQL 18 **[Decidido]** en Docker (local y CI) y Neon (nube), con la misma versión mayor en todos |
| Hosting | Render, plan gratuito |
| IA | Gemini API, nivel gratuito |
| CI | GitHub Actions |

Usar las versiones estables más recientes que sean compatibles entre sí y verificarlas en la documentación oficial antes de fijarlas. La versión de Expo SDK debe ser compatible con el Expo Go disponible en la App Store.

### Estructura del repo

```text
control-de-gastos/
├── CLAUDE.md
├── README.md            # inglés
├── README.es.md
├── LICENSE              # MIT
├── CONTRIBUTING.md      # flujo de trabajo y protección de main
├── SECURITY.md          # políticas y cobertura OWASP
├── docker-compose.yml   # backend y PostgreSQL
├── .env.example
├── .claude/agents/
├── .github/workflows/
├── backend/
├── mobile/
└── docs/
    ├── adr/
    ├── threat-model.md
    ├── aviso-de-privacidad.md
    ├── ai-team.md
    ├── design/
    ├── rfc/
    ├── shortcut-setup.md
    └── PROYECTO.md      # este documento
```

Backend como monolito modular **[Decidido]**: `auth`, `cards`, `ingestion`, `transactions`, `installments`, `categories`, `ai`, `demo`.

### Prácticas de nivel senior [Decidido]

El dueño es Tech Lead. El repo debe mostrar criterio de arquitectura y liderazgo técnico, no solo funcionalidad. Todo es gratuito.

**Arquitectura**

1. **Hexagonal por módulo:** dominio, aplicación, puertos y adaptadores. El dominio no depende de Spring ni de JPA. Pruebas con ArchUnit que fallan si se rompen esas reglas o si un módulo accede a la base o a las clases internas de otro.
2. **Eventos internos con Outbox:** Spring Modulith con su registro de publicación en PostgreSQL. **[Propuesto]** Eventos iniciales: compra recibida, compra confirmada, compra cancelada y categoría corregida. Sin broker externo. Los eventos llevan solo identificadores, nunca el texto de la notificación, para que no sobreviva al borrado de 30 días.
3. **Captura que no pierde datos:** guardar el texto antes de interpretarlo, en la misma petición. Lo que falla queda `POR_REVISAR`, y un reenvío no se registra dos veces. Los eventos internos conservan su idempotencia y se retoman al arrancar. Sin sondeo constante a la base: impediría que Neon se suspenda y agotaría sus horas gratuitas.
4. **API contract-first:** el archivo OpenAPI es la fuente de verdad. El cliente TypeScript de la app se genera desde él. Errores con RFC 9457 (Problem Details). Pruebas de contrato en CI que fallan si la API no cumple el archivo.

**Rendimiento y calidad**

5. **Índices justificados:** cada índice relevante se documenta en un ADR con su `EXPLAIN ANALYZE` antes y después.
6. **Calidad medible:** SonarCloud y JaCoCo con umbral de cobertura. **[Propuesto]** 80% en dominio y aplicación.

**Operación**

7. **Monitoreo de errores con Sentry**, que avisa al dueño cuando algo falla en producción. Llega en la tarea 3.11. Sin datos sensibles en sus eventos ni en los logs.

**Liderazgo técnico**

8. **El repo como si dirigiera un equipo:** issues y tablero de GitHub Projects por fase, plantillas de issue, PR y RFC, CODEOWNERS, commits convencionales, releases semánticos y CHANGELOG automático. `main` protegida **[Decidido]**: PR obligatorio, 0 aprobaciones requeridas, checks de CI obligatorios, conversaciones resueltas y sin push directo. `qa` y `security` revisan con comentarios en el PR; el dueño fusiona.
9. **Agentes de Claude Code como equipo:** documentar en `docs/ai-team.md` cómo el dueño los coordinó como Tech Lead: roles, criterios de aceptación, revisiones, decisiones rechazadas y métricas (tareas, retrabajo y defectos encontrados en revisión).

**Fuera por decisión, con ADR:** microservicios, Kubernetes, Redis y NATS. El ADR explica por qué un monolito modular es suficiente para este caso y cuándo convendría separar servicios.

## 4. Login y sesión

### Decidido

- Solo Google en el MVP, manejado por el backend con Spring Security (OIDC).
- El usuario se identifica por el `sub` de Google, nunca por el correo.
- Tabla `user_identities` desde el inicio para sumar métodos después.
- No unir cuentas automáticamente porque coincida el correo.
- JWT de acceso de 15 minutos.
- La sesión termina 15 días después de entrar, se use o no.
- Token de renovación: rota en cada uso, es revocable, vence con su sesión y se guarda en la base solo como hash.
- En el teléfono, tokens en SecureStore. Nunca en AsyncStorage.
- Límite de intentos y aislamiento de datos por usuario.

### Flujo

1. La app genera `state` y un par PKCE, y abre el navegador en el backend.
2. El backend completa el login con Google.
3. El backend redirige a la app con un código de un solo uso, de 60 segundos, guardado como hash.
4. La app envía el código y el verificador PKCE, y recibe sus tokens.

### Cuidados [Decidido]

- Nunca poner JWT ni token de renovación en la URL de regreso.
- Lista cerrada de direcciones de regreso, comparadas de forma exacta. Mientras la app se distribuya con Expo Go, `exp://` se acepta también en producción, con PKCE obligatorio y código de un solo uso de 60 segundos. Es un riesgo aceptado en `docs/threat-model.md` y se elimina al tener compilación nativa, que usará solo el esquema propio.
- Si se reutiliza un token de renovación ya rotado, o un código de login con su verificador, revocar toda esa sesión.
- Google no acepta una IP de red local como dirección de retorno. Para probar en el iPhone, usar el backend desplegado o un túnel HTTPS.

### Seguridad avanzada [Decidido]

Objetivo: que el login muestre criterio de nivel senior. Todo es gratuito.

**JWT con llaves asimétricas**
- Firmar con ES256. Exponer la llave pública en `/.well-known/jwks.json` con `kid`.
- Rotar llaves sin cerrar sesiones: la anterior sigue válida hasta que venzan sus tokens.
- Validar `iss`, `aud`, `exp` y `nbf`, con tolerancia de reloj pequeña.

**Sesiones y actividad, en una pantalla "Seguridad"**
- Lista de sesiones activas: dispositivo, fecha de inicio y último uso. Cerrar una o todas.
- **[Decidido]** Cerrar otras sesiones pide el código del iPhone, sin depender de Google. Lo comprueba el teléfono, no el servidor. Face ID llega con la compilación nativa, porque Expo Go no lo permite.
- Eventos: inicio de sesión, cierre, sesión revocada, reúso de token detectado, correo retirado de la lista, token de Atajos creado o revocado, reautenticación y cuenta borrada.
- **[Decidido]** Sin datos sensibles en los eventos. Conservarlos 90 días.

**Reautenticación**
- Borrar la cuenta o crear un token de Atajos exige un login con Google reciente.
- **[Decidido]** La app abre el login en una sesión efímera de iOS, que obliga a entrar de nuevo con Google. El backend acepta un ID token emitido para su propio `nonce`, con el mismo `sub` y un `iat` de menos de 5 minutos. No depende de `auth_time`, que Google no entregó en la prueba de la tarea 2.1. Ver el [ADR 0006](adr/0006-reautenticacion.md).

**Tokens con prefijo**
- **[Decidido]** Formato `cdg_rt_…` para renovación, con entropía de al menos 256 bits.
- **[Decidido]** Formato `cdg_ing_…` para Atajos, con la misma entropía.
- Registrar el patrón en gitleaks. Los patrones propios del escaneo de GitHub requieren una organización con plan de pago; aquí se usan sus patrones estándar.

**Tokens atados al dispositivo (DPoP, RFC 9449)**
- La app genera una llave P-256, la guarda en SecureStore y firma una prueba DPoP en cada petición. El token de acceso queda ligado a esa llave (`cnf.jkt`).
- El backend valida firma, método, URL, `iat`, el `jti` contra reúso y, cuando aplique, el `nonce`.
- Usar una librería criptográfica auditada en JavaScript que funcione en Expo Go. Nunca implementar criptografía propia.
- El token de Atajos no usa DPoP; se protege con su alcance limitado y su revocación.
- Se implementa en la **Fase 8**, para no retrasar el resto. La app debe funcionar sin DPoP hasta entonces.

### Quién puede entrar [Decidido]

Solo los correos autorizados por el dueño. Los demás pueden usar el demo.

- **[Decidido]** Lista en una variable de entorno, nunca en el repo.
- **[Decidido]** Por ahora solo se autorizan correos `@gmail.com`. Con otros, Google advierte que el dueño del correo pudo cambiar.
- **[Decidido]** Revisarla en cada inicio de sesión y renovación, usando el correo verificado por Google. Después de autorizar, la identidad sigue siendo el `sub`.
- A quien no esté autorizado: mensaje claro, acceso al demo y no guardar sus datos.

### Modo demo [Decidido]

Botón "Probar demo" sin cuenta de Google. Crea un usuario temporal con datos inventados, aislado de los demás: dos cuentas y sus movimientos, con fechas relativas a hoy. Guarda hasta 200 movimientos en total. Deja de funcionar a las 24 horas y se borra después.

En la Fase 7 se publica también como **demo web**: la misma app en el navegador, solo con el demo y sin login con Google. Su botón "Simular notificación" manda un texto bancario inventado, que pasa por los mismos parsers. **[Por validar]** Definir al planear la fase cómo lo envía, porque crear un token de captura exige un login con Google, y agregar el demo web al modelo de amenazas.

## 5. Captura de compras

### Cómo llega el dato

iOS no permite que una app lea directamente las notificaciones de otra. En iOS 27, Atajos puede ejecutarse al llegar una notificación de una app elegida y usar su título, subtítulo y mensaje.

1. El usuario crea la automatización y elige la app de su banco.
2. Atajos usa "Obtener contenido de URL" para enviar un `POST` al backend.
3. El backend guarda el texto, lo interpreta en la misma petición y responde.

```http
POST /api/v1/ingestions
Authorization: Bearer <token de captura>
Content-Type: application/json

{
  "source": "BANAMEX_APP",
  "body": "..."
}
```

Solo se manda el mensaje: el título no sirve para clasificar, el texto trae la hora de la compra y el servidor sabe cuándo llegó. La respuesta dice si se registró, si quedó por revisar o si se ignoró, sin datos de la compra. Detalles en el [ADR 0018](adr/0018-recepcion-de-notificaciones.md).

### Formato observado de Banamex

Basado en una captura real del dueño. **Todos los ejemplos son inventados y conservan solo el formato.** Los espacios pueden variar al recibir el texto desde Atajos; confirmarlo en la Fase 0.

```text
Retiro/Compra TIENDA AZUL            CIU - CLASICA BANAMEX ADICIONAL 111 monto $ 150.00 el 05/01/27 01:10:20 PM. Auto. 012345
Retiro/Compra GASOLINERA SOL 1       CUA CLASICA BANAMEX222 monto $1,400.00 el 05/01/27 03:15:30 PM. Auto. 654321
Retiro/Compra PAGOS *TIENDAROJATep - CLASICA BANAMEX ADICIONAL 111 monto $ 275.50 el 05/01/27 05:20:10 PM. Auto. 112233
CANCELADA compra por $ 150.00 con su tarjeta CLASICA BANAMEX 111 en TIENDA AZUL el 05/01/2027 02:00:00 PM
Retiro/Compra Cheques M.N. 333 monto $500.00 el 05/01/27 12:00:00 PM. Auto. 12345
Deposito Cheques M.N. 333 monto $2,000.00 el 05/01/27 11:00:00 AM No. Autorizacion 223344. En operaciones con cheque valida tu saldo antes de realizar cualquier operacion.
```

| Ejemplo, en orden | Resultado |
|---|---|
| Compra, tarjeta adicional | Compra de $150.00, tarjeta 111 |
| Compra, terminación pegada | Compra de $1,400.00, tarjeta 222 |
| Comercio con asterisco | Compra de $275.50, tarjeta 111 |
| Cancelación | Cancela la primera compra |
| Cargo a cuenta de cheques | Ignorar |
| Depósito | Ignorar |

**Reglas**

- El título siempre dice "Notificacion"; no sirve para clasificar. Usar el mensaje.
- "Retiro/Compra" no distingue un retiro de una compra. Aceptar solo si corresponde a una tarjeta de crédito registrada. Si el comercio parece cajero, `POR_REVISAR`.
- "Cheques M.N." es cuenta de cheques: ignorar. "Deposito": ignorar. Al reconocerlos se borran, sin esperar 30 días.
- La terminación tiene 3 dígitos y puede venir pegada al producto.
- El comercio trae relleno de espacios y un sufijo de ciudad (`CIU`, `CUA`, `Tep`, `UAU`), a veces pegado al nombre. Guardar el original y mostrar uno limpio. Quitar el sufijo solo si está separado por espacios o se distingue por minúsculas; si está pegado en mayúsculas, dejarlo, para no cortar nombres reales.
- Un mismo comercio puede llegar distinto desde cada banco, con sufijo o número de sucursal. Las reglas de categoría usan el nombre normalizado y el usuario puede corregirlo.
- El `$` puede llevar espacio o no, y los miles llevan coma.
- El año puede tener 2 o 4 dígitos. Usar la hora de la operación, no la de llegada.
- La autorización varía en longitud y puede empezar con cero: guardarla como texto.

**Cancelaciones**

- "CANCELADA" no trae autorización y puede omitir la palabra "ADICIONAL".
- Buscar una compra previa con la misma terminación, monto y comercio normalizado: sin acentos, mayúsculas ni espacios de más. Vale el nombre que escribió el banco o el que puso la persona. **[Propuesto]** Ventana de 30 días.
- Una coincidencia: marcar la compra como `CANCELADO` y excluirla de todos los totales, con sus mensualidades, conservando el historial. Sale del corte de su fecha, aunque ya haya cerrado. Después solo se puede ver o borrar.
- Ninguna o varias, o una que ya tiene devoluciones: `POR_REVISAR`. Al completarla se registra como devolución.
- La fecha de la cancelación es de los últimos 7 días. Otra queda `POR_REVISAR`, para que un texto inventado no llegue a cortes viejos.
- El mismo texto, o la misma cancelación en el mismo segundo, es un reenvío.

**Expresiones de partida**, en sintaxis de Java y probadas con los seis ejemplos. Solo cubren el producto "CLASICA BANAMEX"; generalizar al conocer otros.

```regex
^Retiro/Compra\s+(?<merchant>.+?)(?:\s+-)?\s+(?<product>CLASICA BANAMEX(?:\s+ADICIONAL)?)\s*(?<last3>\d{3})\s+monto\s+\$\s*(?<amount>[\d,]+\.\d{2})\s+el\s+(?<date>\d{2}/\d{2}/\d{2})\s+(?<time>\d{2}:\d{2}:\d{2}\s+[AP]M)\.\s+Auto\.\s+(?<auth>\d+)$
```

```regex
^CANCELADA compra por\s+\$\s*(?<amount>[\d,]+\.\d{2})\s+con su tarjeta\s+(?<product>CLASICA BANAMEX(?:\s+ADICIONAL)?)\s*(?<last3>\d{3})\s+en\s+(?<merchant>.+?)\s+el\s+(?<date>\d{2}/\d{2}/\d{4})\s+(?<time>\d{2}:\d{2}:\d{2}\s+[AP]M)$
```

### Formato observado de Banorte

Las capturas del dueño confirman que la notificación push muestra el mismo texto que el detalle dentro de la app. Su título es "Notificacion de Operacion". Ejemplos inventados:

```text
Hola NOMBRE INVENTADO

Realizaste una COMPRA con tu tarjeta
************4444 en FARMACIA LUNA de
$1,120.50M.N. el 05/Ene/2027 a las 13:10:20
```

```text
Realizaste una COMPRA con tu tarjeta ************4444 en CASA DE TE de $85.00M.N. el 06/Ene/2027 a las 09:05:00
```

**Reglas**

- La terminación tiene 4 dígitos, precedida por asteriscos.
- El texto no dice si la tarjeta es de crédito o débito. Aceptar solo si es una tarjeta de crédito registrada.
- `M.N.` son pesos (MXN) y puede venir pegado al monto. Otra moneda: `POR_REVISAR`.
- El mes es una abreviatura en español (`Ene`, `Dic`) y la hora usa 24 horas. Interpretar con un mapa propio de meses.
- No trae autorización: usar la regla de duplicados sin autorización, con terminación, comercio, monto, fecha y hora con segundos.
- Incluye el nombre completo del usuario. Quitar el saludo **antes de guardar**, también si no se entiende el resto; nunca enviarlo a la IA ni a logs.
- iOS recorta visualmente los textos largos con "…" y a veces oculta la hora. **[Por validar]** si Atajos recibe el texto completo. Si la hora no llega, queda `POR_REVISAR`, con la hora en que llegó como sugerencia.
- El comercio puede contener " de "; cubrirlo con pruebas.
- Cancelaciones, devoluciones y rechazos: formato desconocido. Mientras tanto, `POR_REVISAR`.

Expresión de partida, probada con los dos ejemplos y con textos recortados:

```regex
Realizaste una (?<type>COMPRA) con tu tarjeta\s+\*+(?<last4>\d{4})\s+en\s+(?<merchant>.+?)\s+de\s+\$\s*(?<amount>[\d,]+\.\d{2})\s*(?<currency>M\.N\.)\s+el\s+(?<date>\d{2}/[A-Za-z]{3}/\d{4})(?:\s+a las\s+(?<time>\d{2}:\d{2}:\d{2}))?
```

### Apple Pay

Una compra con Apple Pay en Banamex genera **dos notificaciones**: una de la app del banco, con el formato normal, y otra de Wallet, con menos datos. Confirmado por el dueño con una compra.

- **[Decidido]** El MVP usa solo la app del banco. No crear automatización para Wallet, porque duplicaría las compras.
- La guía de Atajos debe decirlo: elegir la app del banco, no Wallet.
- **[Por validar]** que Banorte se comporte igual.
- Si algún banco no notificara sus compras con Apple Pay, evaluar Wallet como fuente en una versión posterior, con conciliación entre fuentes.

### Token de captura [Decidido]

- Distinto al de sesión y revocable desde Ajustes.
- Uno activo por usuario: crear otro revoca el anterior.
- Solo permite **registrar** notificaciones; no puede leer ni editar nada. Única excepción, aprobada por el dueño: la cancelación que manda el banco cancela la compra que le corresponde.
- **[Decidido]** Se muestra una sola vez y se guarda como hash. Ver el [ADR 0017](adr/0017-token-de-captura.md).
- No vence, para no perder compras sin que el usuario lo note. Deja de servir al revocarlo, al borrar la cuenta o al retirar el correo de la lista autorizada.
- Si hay un aviso de privacidad nuevo sin aceptar, la captura sigue con el que ya se aceptó, salvo que el nuevo cambie la captura.
- La guía debe advertir que no se comparta el atajo, porque contiene el token.

### Reglas [Decidido]

- El teléfono manda el texto tal cual; el backend lo interpreta.
- `source` indica el origen: `BANAMEX_APP` o `BANORTE_APP`. Cada uno tiene su parser.
- Excepción al guardado: quitar el nombre del usuario antes de escribir en la base.
- Un texto sin ningún monto se ignora y no se guarda: suele ser publicidad o un código de seguridad. Es la única excepción a "lo desconocido queda `POR_REVISAR`".
- Guardar primero e interpretar después, en la misma petición. El texto se guarda ya como `POR_REVISAR`, en su propia transacción, y cambia al interpretarlo: si el parser falla o el servidor se detiene, sigue a la vista. Sin reintentos ni cola de errores.
- Un parser independiente por banco, con sus propias pruebas.
- Ignorar compras rechazadas y cualquier movimiento que no sea compra o devolución, solo si el parser los reconoce con certeza. Lo desconocido queda `POR_REVISAR`.
- Tarjeta no registrada: `POR_REVISAR`, para no mezclar débito.
- Moneda extranjera sin monto en pesos: `POR_REVISAR`.
- El texto original se borra a los 30 días. De la tarjeta, solo la terminación (3 dígitos en Banamex, 4 en Banorte).
- **[Propuesto]** A los 30 días se borra el registro ya resuelto. Uno pendiente pierde el texto y la autorización, y conserva los demás datos reconocidos, para poder completarlo.
- Captura manual siempre disponible.

### Duplicados

- Reenvío de la misma notificación: se registra una vez.
- **[Decidido]** Dos cafés iguales seguidos son dos compras: los distingue la autorización en Banamex y la hora con segundos en Banorte. No hay un estado de posible duplicado.
- **[Propuesto]** Si la notificación trae número de autorización, es duplicado cuando coinciden banco, tarjeta, autorización, monto y fecha de operación.
- **[Propuesto]** Sin autorización: es duplicado si coinciden banco, terminación, comercio, monto y hora con segundos. Si el texto llega sin hora, no se puede saber: queda `POR_REVISAR`, para no descartar una compra en silencio. Se compara durante los 30 días que se guarda el registro; después ya no hace falta.

### Devoluciones [Decidido]

- Restan del gasto y se ligan a la compra original si se encuentra.
- Se pueden capturar a mano.

## 6. Tarjetas y periodos

### Decidido

- Alta con banco, alias, terminación (3 dígitos en Banamex, 4 en Banorte), día de corte y días para pagar.
- Nunca pedir ni guardar número completo, CVV o vigencia.
- Límite de gasto opcional por cuenta, con aviso dentro de la app al 80%. **[Propuesto]** En compras a MSI cuenta la mensualidad del corte, no el monto completo.
- Pantalla principal: gasto del periodo por cuenta, días para el corte y últimas compras.

### Cuenta con varias tarjetas [Decidido]

Una cuenta de crédito puede tener varias tarjetas con terminación distinta. En el caso del dueño, una física y una virtual comparten fecha de corte. Banamex muestra la virtual como "ADICIONAL".

- Corte, días para pagar y límite pertenecen a la cuenta.
- La pantalla principal muestra el total de la cuenta y el desglose por tarjeta.
- Tipos: física, virtual y adicional. Lo elige el usuario; no deducirlo de la palabra "ADICIONAL".
- Si cambia la terminación de una tarjeta, se desactiva la anterior y se agrega la nueva en la misma cuenta, sin perder historial. Corregirla solo se permite mientras no tenga movimientos.
- Una cuenta o tarjeta sin movimientos se puede eliminar. Con ellos, se archiva o se desactiva, y se puede restaurar o activar.
- El banco y la fecha de inicio de una cuenta no cambian. Banamex conserva al menos una tarjeta activa.

### Desde cuándo cuenta [Decidido]

- Al agregar una cuenta, el usuario elige desde cuándo cuenta: entre el inicio del corte actual y hoy. Las compras anteriores a hoy las captura a mano. La app no importa movimientos ni pide saldo inicial.
- Si la cuenta empieza después del inicio del corte, el primer periodo se muestra como "corte parcial", con la fecha de inicio, para no confundirlo con el total del banco.

### Compras por revisar [Decidido]

No se suman al gasto. La pantalla principal muestra aparte cuántas hay y su monto conocido, por ejemplo: "2 compras por revisar: $450.00". Si alguna no tiene monto, lo dice: "3 compras por revisar: $450.00 y 1 sin monto".

### Fecha de corte variable [Decidido]

Los dos bancos tienen un día de corte nominal y lo mueven si cae en día inhábil bancario (sábado, domingo o festivo), en sentidos opuestos: **confirmado por el dueño** (los datos no se guardan en el repo).

| | Banamex: `DIA_HABIL_ANTERIOR` | Banorte: `SIGUIENTE_DIA_HABIL` |
|---|---|---|
| Corte en día inhábil | Se adelanta al día hábil anterior | Se recorre al siguiente día hábil |
| Fecha límite de pago | **Día nominal** + 20 días naturales | **Corte real** + 20 días naturales |
| Pago en día inhábil | Siguiente día hábil | Siguiente día hábil |

- **Ejemplo de Banamex:** si el día N cae en sábado, corta el viernes N-1 y el pago cuenta desde N. **[Por validar]** El dueño lo vio en un sábado; falta confirmar domingo y festivo.
- **Ejemplo de Banorte:** si N cae en sábado, corta el lunes N+2; si cae en domingo y el lunes es festivo, corta el martes N+2. En día hábil corta ese mismo día. Usar días inventados en ejemplos y datos de prueba.
- El periodo va del día siguiente al corte anterior real hasta el corte real, inclusive; su duración varía.
- Cada cuenta tiene tipo de corte: `DIA_HABIL_ANTERIOR` o `SIGUIENTE_DIA_HABIL`, con días de pago configurables (20 por omisión). La app propone el del banco.
- Al cambiar el día o el tipo de corte, los periodos cerrados no cambian. El abierto termina en el primer corte de la regla nueva que sea hoy o después.
- Calendario de días inhábiles bancarios de México (sábados, domingos y los que publica la CNBV), versionado como datos y actualizable cada año.
- El corte calculado se muestra como **estimado** hasta que el usuario confirme el real con su estado de cuenta; al confirmarlo, la app reasigna compras y avisa qué cambió. Solo se confirma un periodo cerrado, y se puede corregir o volver al estimado.
- Pruebas obligatorias: corte en sábado, en domingo, en domingo seguido de festivo, en 1 de enero, y pago que cae en domingo.

### Fecha de operación vs. fecha de cargo [Decidido]

Los estados de cuenta asignan cada compra al periodo por su **fecha de cargo**, que puede ser 1 a 3 días después de la operación. La notificación solo trae la fecha de operación.

- Asignar por fecha de operación, pero marcar como **"cerca del corte"** las compras de los últimos 3 días hábiles del periodo.
- La pantalla de inicio indica que esas compras podrían pasar al siguiente corte.
- Al confirmar el corte real, el usuario puede mover cualquiera de ellas de periodo, también una devolución. Mover no es una edición: no va al historial ni cuenta para el máximo diario. Una corrección posterior del corte conserva lo movido; cambiar la fecha o la cuenta de la compra lo deshace.

### Terminación en notificaciones de Banorte [Decidido]

En Banorte, la terminación que aparece en la notificación corresponde a la **cuenta**, no al plástico: el número de tarjeta cambia con una reposición o una adicional, pero la notificación sigue mostrando la misma terminación.

- Para Banorte, la cuenta guarda la terminación de notificación y el parser la usa para identificar la cuenta.
- Las tarjetas (titular, adicional, reposición) se registran solo como información; las compras de Banorte se asignan a la cuenta y opcionalmente a una tarjeta.
- **[Por validar]** Qué terminación muestra la notificación de una compra con tarjeta adicional.

### Reglas de cálculo [Propuesto]

- Zona horaria: `America/Mexico_City`.
- El periodo inicia el día siguiente al corte anterior (real si está confirmado, si no el estimado) y termina el día de corte, inclusive.
- Si el mes no tiene ese día, usar el último del mes.
- El corte y la fecha límite de pago se mueven según el tipo de corte de la cuenta. Un periodo no se guarda: se calcula, con un número que no cambia ([ADR 0014](adr/0014-periodos-calculados.md)).
- Si la CNBV aún no publica los días inhábiles de un año, solo se saltan sábados y domingos, y la app avisa que la fecha puede cambiar.
- Dinero con `NUMERIC(12,2)` y `BigDecimal`. Nunca `float` ni `double`.

### Categorías [Decidido]

Lista fija en el MVP: Supermercado, Restaurantes, Transporte y gasolina, Salud, Hogar y servicios, Compras en línea, Ropa, Entretenimiento, Suscripciones, Educación, Viajes y Otros.

## 7. Meses sin intereses (MSI)

### Decidido

- Toda compra entra como pago único.
- El usuario la edita y activa "Fue a meses": 3, 6, 9, 12, 18 o 24 meses.
- Vista previa antes de guardar: "$12,000 a 12 meses = $1,000 por corte".
- La primera mensualidad cae en el corte de la compra (confirmado en estados de cuenta de Banorte). No se elige aparte: si se mueve la compra de periodo, sus mensualidades la siguen.
- La última mensualidad ajusta los centavos.
- Se puede cambiar el plazo o volver a pago único; la app recalcula todo.
- Devolución total: cancela mensualidades pendientes y acredita las que ya pasaron.
- Devolución parcial: se registra como cualquier devolución, en el corte de su fecha. Las mensualidades no cambian.
- Si varias devoluciones completan el monto, la última cancela lo pendiente y ajusta la diferencia, para que la compra termine en cero.
- La pantalla principal muestra lo que toca en este corte y lo que falta después de él.
- Movimientos muestra aparte las mensualidades de compras de cortes anteriores, para que la lista cuadre con el total.
- Poner, cambiar o quitar los meses no es una edición: no va al historial ni cuenta para el máximo del día.
- Si el monto es tan pequeño que una mensualidad quedaría en menos de un centavo, ese plazo no se ofrece.

### Edición

Se pueden cambiar comercio, categoría, fecha y monto. El valor original y cada cambio quedan en un historial.

Cada usuario puede hacer hasta 15 ediciones al día. **[Decidido]** Borrar una compra no cuenta como edición: es definitivo y borra también su historial. Por eso devuelve las ediciones que esa compra tuvo ese día. **[Decidido]**

### Casos de prueba obligatorios

| Caso | Resultado esperado |
|---|---|
| $12,000 a 12 meses | 12 mensualidades de $1,000.00 |
| $1,000 a 3 meses | $333.33, $333.33 y $333.34 |
| Cambiar de 12 a 6 meses | Se recalcula sin duplicar mensualidades |
| Volver a pago único | Todo el monto en el corte de la compra |
| Corte el día 31, en febrero | Último día de febrero, o el día hábil que corresponda al banco |
| Devolución total tras 3 de 12 mensualidades | Cancela 9 y acredita 3 |
| $1,000.00 a 6 meses | 5 de $166.67 y la última de $166.65 |

En todos los casos, la suma de mensualidades debe ser igual al monto de la compra.

## 8. Agente dentro de la app

Principio: **primero reglas, IA solo cuando hace falta**.

| Agente | Cuándo actúa | Qué devuelve |
|---|---|---|
| Categorizador | El comercio es nuevo | Una categoría de la lista permitida y confianza |

Cada comercio se consulta una sola vez y su respuesta se guarda. Un fallo no cuenta como respuesta: la siguiente compra de ese comercio vuelve a preguntar. **[Propuesto]** Distinguir lo que eligió la IA de lo que eligió el usuario; dónde se guarda se decide en la Fase 6. Si el usuario corrige una categoría, vale para las siguientes compras de ese comercio, que ya no pasa por la IA.

**Categoría por comercio [Decidido]**

- Una compra capturada toma la última categoría que la persona eligió para ese comercio, en cualquier banco y en cualquiera de sus compras, también las hechas a mano. Sin una, suma y queda sin categoría.
- Gana la elección más reciente, aunque sea en una compra vieja. Quitar la categoría también es elegir. Dejarla vacía en una compra nueva no, ni heredarla.
- El comercio es el que escribió el banco, normalizado, aunque la persona renombre la compra. En una hecha a mano, el que tiene hoy.
- Al completar un pendiente decide la persona: si no elige categoría, queda sin ella, y no cuenta como elección.
- Sale de sus propias compras, sin una tabla de reglas: si borra aquellas donde eligió, se olvida. Cambiar una categoría no cambia las demás compras.

**[Decidido]** No hay agente extractor: lo que el parser no reconoce queda `POR_REVISAR` y lo completa el usuario.

### Harness

- Salida estructurada validada contra un esquema.
- Solo acepta categorías de la lista.
- Tiempo máximo y límite diario por usuario. Un solo intento, sin reintentos.
- Confianza baja: la compra queda sin categoría. Umbral inicial de 0.80 **[Propuesto]**, por ajustar con evaluaciones.
- Un log por ejecución, con modelo, duración y resultado. **Nunca** el comercio.
- El comercio se trata como dato, nunca como instrucción. El agente no tiene herramientas para modificar datos.
- Evaluación con unos 50 comercios inventados y resultados publicados en el README.
- Proveedor y modelo detrás de una interfaz y configurables.

### Gemini gratuito [Decidido]

- Google puede usar el contenido del nivel gratuito para mejorar sus productos.
- Los términos del nivel gratuito piden no enviar información sensible, confidencial o personal. Por eso Gemini recibe **solo el nombre del comercio**, sin números largos. El texto de la notificación nunca se envía.
- Viene apagada. El usuario la activa después de un aviso claro y puede apagarla. El aviso dice que algunos comercios llevan el nombre de una persona.
- El demo nunca usa IA real.
- Sin IA, sin cuota o si falla, la compra se suma al gasto y queda sin categoría.
- Verificar los límites y modelos vigentes antes de implementar.

### Aviso de privacidad [Decidido]

La app guarda datos financieros de personas autorizadas, así que incluye un aviso de privacidad breve, en español y en lenguaje claro.

- Visible en la pantalla de bienvenida y en Ajustes. Quien entra con Google debe aceptarlo una vez; registrar versión y fecha de aceptación.
- **Contenido mínimo [Propuesto]:** responsable y contacto; qué datos se recaban (perfil de Google, notificaciones bancarias, compras y tarjetas por terminación); para qué se usan; qué no se recaba (número completo, CVV, claves del banco); servicios que procesan datos (Google, Gemini si está activo, Neon y Render); el aviso de que Gemini recibe solo el comercio y su versión gratuita puede usarlo; conservación (texto original 30 días); cómo ejercer derechos de acceso, rectificación, cancelación y oposición, y cómo borrar la cuenta.
- Borrar la cuenta elimina sus datos de forma definitiva. **[Propuesto]** Plazo máximo de 30 días para respaldos del proveedor.
- El demo no requiere aceptación: no usa una cuenta de Google ni guarda nombre o correo. Sí guarda el modelo del dispositivo y las fechas de uso, y se borra después de 24 horas. La bienvenida muestra el aviso junto a su botón.
- Guardarlo como `docs/aviso-de-privacidad.md` y servirlo también desde el backend.
- **[Decidido]** Como el repositorio es público, el texto no lleva nombre, domicilio ni correo. El correo de contacto es una cuenta dedicada y sale de una variable de Render.
- **[Por validar]** Revisarlo contra la ley mexicana vigente de protección de datos personales antes de invitar a otras personas. No es asesoría legal. Pendiente conocido: la ley vigente (DOF, 20 de marzo de 2025, artículo 15) pide la identidad y el domicilio del responsable, que el aviso todavía no lleva.

## 9. Modelo de datos inicial [Propuesto]

| Tabla | Contenido |
|---|---|
| `users` | Perfil, versión y fecha de aceptación del aviso, preferencia de IA, si es demo y cuándo vence |
| `user_identities` | Proveedor y `sub`; combinación única |
| `sessions` | Dispositivo, inicio, último uso, vencimiento, revocación y motivo |
| `refresh_tokens` | Hash, sesión, estado y vencimiento |
| `login_codes` | Hash, reto PKCE, propósito, versión del aviso mostrada, vencimiento y uso |
| `reauthentication_requests` | Usuario, sesión, reto PKCE, nonce como hash, vencimiento y uso |
| `reauthentication_permissions` | Hash, usuario, sesión, vencimiento y uso |
| `security_events` | Usuario, sesión, tipo, dispositivo y fecha; sin IP, correo ni tokens |
| `ingestion_tokens` | Hash, dispositivo, creación y último uso. Una fila por usuario; revocar la borra |
| `credit_accounts` | Banco, alias, terminación de notificación (Banorte), fecha de inicio, límite, versión y si está archivada |
| `cutoff_rules` | Día de corte, tipo de corte y días para pagar, y desde qué periodo aplican |
| `statement_cutoffs` | Corte real confirmado por periodo |
| `cards` | Cuenta, terminación, alias, tipo (física, virtual o adicional) y si está activa |
| `ingestion_events` | Origen, texto temporal, datos reconocidos con su autorización, motivo, movimiento asociado, estado y fecha de llegada, de la que salen los 30 días |
| `transactions` | Tipo, monto, moneda, comercio, fecha, autorización (como texto), categoría, cuándo la eligió la persona, comercio normalizado y si lo escribió el banco, estado, compra original, periodo al que se movió a mano y plazo en meses. Las mensualidades se calculan, no se guardan |
| `transaction_changes` | Historial de ediciones |

Los días inhábiles bancarios y las categorías del MVP no son tablas ([ADR 0014](adr/0014-periodos-calculados.md)).

Un movimiento está `CONFIRMADO` o `CANCELADO`. `POR_REVISAR` y `DESCARTADO` son estados de una notificación, en `ingestion_events`: así lo pendiente no puede entrar en ningún total.

Toda consulta de datos personales debe filtrar por el usuario autenticado.

## 10. API inicial [Propuesto]

| Método | Ruta | Uso |
|---|---|---|
| GET | `/api/v1/auth/google/start` | Iniciar login |
| POST | `/api/v1/auth/exchange` | Cambiar código por tokens |
| POST | `/api/v1/auth/refresh` | Renovar sesión |
| POST | `/api/v1/auth/logout` | Cerrar sesión |
| POST | `/api/v1/auth/demo` | Entrar al demo |
| GET, PATCH, DELETE | `/api/v1/me` | Ver, configurar y borrar cuenta |
| GET, POST, DELETE | `/api/v1/ingestion-tokens` | Token de Atajos, uno activo |
| POST | `/api/v1/ingestions` | Recibir notificación |
| CRUD | `/api/v1/credit-accounts` | Cuentas de crédito. `/{accountId}/archived` las archiva o restaura |
| POST, PUT, DELETE | `/api/v1/credit-accounts/{accountId}/cards` | Tarjetas de cada cuenta |
| PUT, DELETE | `/api/v1/credit-accounts/{accountId}/periods/{period}/cutoff` | Confirmar el corte real de un periodo cerrado, o volver al estimado |
| GET | `/api/v1/credit-accounts/{accountId}/summary` | Lo que muestra Inicio de una cuenta: límite, tarjetas, categorías, últimos movimientos y pagos pendientes |
| CRUD | `/api/v1/transactions` | Movimientos y captura manual, de un periodo a la vez |
| PUT | `/api/v1/transactions/{id}/period` | Mover una compra al siguiente periodo, o regresarla |
| PUT, DELETE | `/api/v1/transactions/{id}/installment-plan` | Poner o quitar MSI |
| GET | `/api/v1/ingestions` | Lo que está por revisar, con el token de sesión |
| POST | `/api/v1/ingestions/{ingestionId}/review` | Completar o descartar un pendiente |

Las rutas de `auth` ya construidas, con el callback de Google, JWKS, sesiones, reautenticación y aviso, están en `api/openapi.yaml`.


Documentar con OpenAPI y usar un formato de error uniforme.

## 11. Pantallas

1. **Bienvenida:** entrar con Google o probar demo.
2. **Inicio:** gasto del corte, días restantes, MSI pendientes y últimas compras.
3. **Movimientos:** lista con filtros por tarjeta, periodo y categoría.
4. **Detalle y edición:** datos, "Fue a meses" con vista previa e historial.
5. **Por revisar:** lo que no se pudo registrar solo, con su motivo y dos acciones: "Completar", que abre el formulario de una compra ya lleno, y "Descartar". Si falta el monto o el comercio, muestra el mensaje original mientras exista.
6. **Tarjetas:** alta y edición.
7. **Conectar Atajos:** guía paso a paso, token y prueba de conexión.
8. **Ajustes:** IA, tokens, cerrar sesión y borrar cuenta.

Interfaz en español, con estados de carga, vacío y error, y soporte de accesibilidad.

### Diseño [Decidido]

Claro y fácil de leer, con los indicadores y las alertas principales a la vista. Tema claro en el MVP; el oscuro pasa a la versión posterior.

**[Propuesto]** Color principal verde azulado. Reservar rojo y ámbar para alertas, siempre acompañados de texto o icono.

**Indicadores de la pantalla principal, en orden [Propuesto]**

1. Gasto del corte actual, en grande, y porcentaje del límite.
2. Días para el corte y fecha límite de pago.
3. Compras por revisar: explican por qué puede faltar gasto, y no dependen de la cuenta elegida.
4. Mensualidades MSI de este corte y total pendiente.
5. Gasto por tarjeta y principales categorías.
6. Últimas compras.

**Alertas dentro de la app [Propuesto]**

| Alerta | Cuándo |
|---|---|
| Cerca del límite | Al llegar al 80% |
| Límite superado | Al pasar del 100% |
| Corte próximo | 3 días antes |
| Pago próximo | 3 días antes de la fecha límite |
| Por revisar | Mientras haya compras pendientes |

La app no sabe si ya se pagó la tarjeta; la alerta de pago es un recordatorio que el usuario puede ocultar hasta cerrar la app.

## 12. Agentes de desarrollo en Claude Code [Decidido]

Crear en `.claude/agents/`:

| Agente | Responsabilidad | Permisos |
|---|---|---|
| `cto` | Decide el *cómo*: arquitectura, plan técnico, ADR y tickets | Lectura, documentación e issues |
| `product` | Decide el *qué* y el *para qué*: historias de usuario, criterios de aceptación y prioridad | Lectura, documentación e issues |
| `designer` | Convierte los mockups en tema y componentes, revisa que cada pantalla se apegue y cuida la accesibilidad | Edita `mobile/src/theme/` y `docs/design/`; revisa el resto |
| `backend` | API, base de datos y parsers | Edita `backend/` |
| `mobile` | Pantallas y conexión con la API | Edita `mobile/` |
| `qa` | Pruebas y casos límite | Edita pruebas |
| `security` | Revisa login, tokens y datos sensibles | Solo lectura |

**El dueño es el Tech Lead.** No existe un agente con ese rol: el dueño aprueba planes, fusiona PR y resuelve conflictos entre agentes. Es la historia que cuenta `docs/ai-team.md`.

**Límites entre roles:** si `product` y `cto` no coinciden, `product` decide el alcance y `cto` la solución técnica; si el conflicto sigue, decide el dueño. `designer` no cambia lógica ni flujos; propone y `product` aprueba.

**Contexto:** los prompts de los agentes son cortos. Ninguno copia este documento: todos leen `docs/PROYECTO.md`, los ADR y `docs/design/` cuando lo necesitan. Así no se desactualizan ni gastan uso de más.

**Diseño:** los mockups y la guía visual se hacen en Claude (fuera de Claude Code) y se guardan en `docs/design/`. `designer` trabaja a partir de ellos.

**Coordinación:** el CTO define el plan y los criterios de aceptación. Si un subagente no puede delegar en otros, la sesión principal reparte el trabajo siguiendo ese plan. Verificar el comportamiento y el formato vigentes en la documentación de Claude Code.

**Consumo:** el plan es Claude Pro y comparte límites con el chat. Son siete agentes, pero se invocan solo cuando su rol aporta: `product` al iniciar cada fase, `designer` en tareas de interfaz y `security` en PR de autenticación o datos sensibles. Trabajar en secuencia salvo que el paralelo aporte algo claro.

**Tickets:** al aprobarse el plan, `cto` y `product` crean los issues con `gh`, agrupados por fase, con criterios de aceptación. El dueño los revisa antes de empezar.

### Reglas para `CLAUDE.md`

- Trabajar por fases y **esperar aprobación del dueño antes de pasar a la siguiente**.
- Ninguna tarea termina sin pruebas que pasen.
- Nunca subir claves, tokens ni notificaciones reales. Usar ejemplos inventados.
- Nunca agregar estados de cuenta, capturas ni notificaciones reales, aunque el dueño los mencione.
- No registrar en logs textos de notificaciones, tokens ni correos.
- Cambios de base de datos solo con Flyway.
- Código, commits y README principal en inglés; app en español.
- Commits pequeños con formato de commits convencionales; un PR por tarea, con plantilla.
- Respetar la arquitectura hexagonal y los límites de módulo; si una regla de ArchUnit estorba, proponer un ADR, no desactivarla.
- Registrar en `docs/ai-team.md` las decisiones y revisiones importantes de cada fase.
- Si algo contradice este documento, preguntar.

### Razones de las decisiones clave

Para que los agentes no reabran decisiones ya tomadas:

| Decisión | Razón |
|---|---|
| Solo Google en el MVP | Menos código y ninguna contraseña que proteger o recuperar |
| Atajos envía al backend | Expo Go no admite código nativo; no se paga la cuenta de Apple |
| Solo crédito, compras y devoluciones | Evita contar doble con pagos de tarjeta y transferencias |
| Solo la app del banco, no Wallet | Banamex notifica también las compras con Apple Pay |
| Reglas primero, IA después | Costo, velocidad y privacidad |
| Gemini gratuito, solo con el comercio | Costo cero; el nivel gratuito puede usar lo enviado |
| Interpretar la notificación en la misma petición | Es un texto corto; reintentos y colas no aportan aquí |
| Demo web | Nadie más puede abrir la app con facilidad en Expo Go |
| Monolito modular | Una persona, costo cero; microservicios no aportan aquí |
| Todo gratis; sin Apple Developer | Decisión de costo del dueño |
| Repo público e incremental | Mostrar avance real a reclutadores |

## 13. Fases

### Fase 0: validar lo riesgoso

- [ ] El dueño crea una automatización que guarde el texto de la notificación en Notas, **sin enviarlo a ningún servidor**.
- [x] Conocer el formato visible de Banamex: compra, cancelación, cheques y depósito.
- [x] Confirmar que Atajos entrega el texto completo de Banamex, también con el teléfono bloqueado.
- [x] Conocer el formato del detalle de compra de Banorte dentro de su app.
- [x] Conocer el texto de la notificación push de Banorte.
- [x] Confirmar que Atajos entrega completo el texto de Banorte, aunque en pantalla se vea recortado.
- [x] Apple Pay en Banamex: avisan el banco y Wallet. Se usa solo la del banco.
- [ ] Confirmar lo mismo con Banorte.
- [x] Regla de corte de Banorte confirmada con estados de cuenta.
- [ ] Obtener en ambos bancos una compra rechazada y una en moneda extranjera; en Banorte, también una cancelación. No detiene la Fase 5: lo que no se reconozca queda `POR_REVISAR`.
- [ ] Crear ejemplos inventados que conserven el formato real.

**Listo cuando:** se sabe si cada banco funciona con Atajos. Si uno falla, usar captura manual para ese banco y reconsiderar con el dueño.

### Fase 1: base del repo

- [x] Hexagonal con pruebas de ArchUnit, Spring Modulith con Outbox y OpenAPI como fuente con cliente generado.
- [x] Gobierno del repo: tablero, plantillas, CODEOWNERS, `main` protegida, commits convencionales, releases semánticos, gitleaks y escaneo de secretos de GitHub antes del primer push.
- [x] SonarCloud y JaCoCo con umbrales.
- [x] ADR iniciales: monolito modular, hexagonal y lo que se dejó fuera.
- [x] Modelo de amenazas inicial (STRIDE) y `SECURITY.md`. Actualizarlos al cerrar cada fase.
- [x] Seguridad en CI: CodeQL y Dependabot.
- [x] Estructura, licencia MIT, `CLAUDE.md`, agentes, Docker, CI, migración inicial y endpoint de salud.
- [x] Despliegue temprano en Render y Neon, con memoria y arranque medidos.
- [x] Medir en el iPhone si una petición de Atajos sobrevive al arranque en frío de Render, con datos inventados.

**Listo cuando:** un clon nuevo arranca siguiendo el README y CI pasa.

### Fase 2: login

- [x] Google, sesión, demo y pantallas de bienvenida y ajustes.
- [x] Aviso de privacidad y su aceptación.
- [x] ES256 con JWKS, pantalla de Seguridad, eventos, reautenticación y tokens con prefijo. El de Atajos, `cdg_ing_`, llega en la Fase 5.

**Listo cuando:** funciona en el iPhone con Expo Go y pasan las pruebas de rotación, revocación, correos no autorizados y aislamiento entre usuarios.

### Fase 3: tarjetas y movimientos manuales

- [x] Tarjetas, periodos, compras, devoluciones, edición e historial.

### Fase 4: MSI

- [x] Planes, vista previa, recálculo, totales en Inicio y devoluciones, con todos los casos de la sección 7.

### Fase 5: captura automática

- [x] Token de captura, ingesta, parser de Banamex, reenvíos, "Por revisar" y [guía de Atajos](shortcut-setup.md).
- [x] Parser de Banorte cuando el primero funcione de principio a fin.
- [x] Categoría por comercio, a partir de las compras del usuario, con su índice documentado.

### Fase 6: categorizador con IA

- [ ] Categorizador, harness, interruptor en Ajustes y evaluación.

### Fase 7: portafolio

- [ ] Demo web publicado, con el botón "Simular notificación".
- [ ] Video de un minuto en el iPhone, capturas, diagrama y README en ambos idiomas, con el enlace al demo.
- [ ] Un escaneo base de OWASP ZAP contra el entorno desplegado, con su resultado documentado.
- [ ] Resumen del trabajo con los agentes, a partir de `docs/ai-team.md`, y ADR al día.

**Listo cuando:** un reclutador entiende el proyecto en un minuto y puede probar el demo desde un enlace, sin cuenta ni instalación.

### Fase 8: DPoP

- [ ] Llave en la app, pruebas DPoP, tokens ligados a la llave y validación en el backend.
- [ ] Pruebas: token robado sin la llave es rechazado; prueba reutilizada es rechazada.

**Listo cuando:** funciona en el iPhone con Expo Go y el README explica el ataque que evita.

> Las "fases" de esta sección forman el MVP. Lo que se deja para después está en "Versión posterior (v2)", en la sección 2.

## 14. Pruebas

- **Unitarias:** parsers, periodos, MSI, reenvíos y borrado del nombre del usuario.
- **Integración:** PostgreSQL real con Testcontainers.
- **Seguridad:** un usuario no accede a datos de otro (BOLA) y el token de captura no puede leer.
- **OWASP acotado:** pruebas de autenticación, sesiones y control de acceso. `SECURITY.md` incluye una tabla que relaciona cada prueba con su requisito de ASVS nivel 2 o del API Security Top 10. No se busca cubrir ASVS completo.
- **IA:** modelo simulado en CI; evaluación real aparte, para no gastar la cuota.
- **App:** login, edición a MSI y pendientes.
- **Arquitectura:** ArchUnit y reglas de módulos de Spring Modulith.
- **Contrato:** la API cumple el archivo OpenAPI.

## 15. Riesgos por validar

| Riesgo | Qué hacer |
|---|---|
| Banamex o Banorte podrían no funcionar con el disparador de Atajos | Es la Fase 0; validar antes de programar la captura |
| Render gratuito se duerme a los 15 minutos y tarda cerca de un minuto en despertar. **Atajos podría agotar su espera y perder la compra** | Medirlo en el iPhone al cerrar la Fase 1. Si falla, evaluar un ping periódico que no toque la base, otro hosting, o que el atajo guarde localmente lo no enviado |
| iOS puede saltarse notificaciones sin avisar: hay [reportes con iOS 27.0.1](https://developer.apple.com/forums/thread/852334) | El dueño compara unos días lo recibido con los movimientos del banco. Si faltan muchas, reconsiderar la fase. Captura manual siempre disponible |
| El banco cambia el texto de sus notificaciones | Parser por banco y "Por revisar" |
| Expo Go necesita un servidor de desarrollo o una actualización publicada | Otras personas usan el demo web de la Fase 7; el video tampoco depende de esto |
| Cambian los planes gratuitos | Verificar los límites de Neon, Render y Gemini al desplegar |

## 16. Costos

| Servicio | MVP |
|---|---|
| GitHub, Neon, Render, Expo Go, Google OAuth y Gemini | $0 dentro de sus límites gratuitos |
| Claude Pro | Ya contratado; no incluye uso de la API |
| Apple Developer Program | 99 USD al año, solo para TestFlight o App Store |

## 17. Primer mensaje para Claude Code

```text
Lee docs/PROYECTO.md completo. Actúa como CTO del proyecto.

1. Dime si encuentras contradicciones, riesgos o decisiones faltantes.
2. Verifica en documentación oficial las versiones del stack y su compatibilidad.
3. Dame la guía de la Fase 0 para hacerla en mi iPhone.
4. Propón el plan de la Fase 1 con tareas y criterios de aceptación.

No escribas código hasta que apruebe el plan. Al terminar cada fase,
muéstrame qué cambió, qué pruebas pasaron y espera mi aprobación.
```
