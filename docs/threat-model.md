# Modelo de amenazas

Se actualiza al cerrar cada fase. **Implementado** indica la tarea que lo comprueba; **Fase N**, cuándo se construye. Los riesgos con detalle propio están al final, como RA (aceptados) y RP (con controles).

## Activos y límites de confianza

- **Activos:** cuentas de crédito y tarjetas, con su nombre, terminación, fechas y límite de gasto; compras y devoluciones; texto de las notificaciones, durante 30 días; tokens de sesión y de captura; cuenta de Google del usuario; secretos de Neon, Render, Google, Gemini y SonarQube Cloud. El DSN de Sentry no es un secreto: solo permite enviar errores.
- **Límites de confianza:** el iPhone (Atajos y la app en Expo Go), internet, el backend en Render, la base en Neon, Google como proveedor de identidad, Gemini, Sentry y GitHub con su CI.
- **Fuera de alcance:** el banco y sus credenciales, que la app nunca pide, y un iPhone con jailbreak.

```mermaid
flowchart LR
  subgraph Phone[iPhone]
    S[Atajos]
    M[App en Expo Go]
  end
  S -->|token de captura| API[Backend en Render]
  M -->|JWT| API
  M -->|login| G[Google]
  API -->|OIDC| G
  API -->|TLS| DB[(Neon)]
  API -->|solo el comercio| AI[Gemini]
  API -->|tipo y lugar del error| ER[Sentry]
  M -->|tipo y lugar del error| ER
  GH[GitHub y CI] -->|despliegue| API
```

## Análisis STRIDE

### Login (Fase 2)

| | Amenaza | Control | Estado |
|---|---|---|---|
| S | Otro proyecto en Expo Go recibe el código de regreso | PKCE obligatorio, lista exacta de direcciones y código de un solo uso de 60 s, que un verificador incorrecto también gasta. Reutilizarlo con su verificador cierra la sesión que abrió, mientras la purga no lo borre ([RA-01](#ra-01-regreso-del-login-por-exp-en-producción)) | Implementado (2.7, 2.18) |
| S | Entra una cuenta de Google no autorizada | Lista exacta de correos en una variable de entorno, solo `@gmail.com` y con `email_verified=true`; vacía, no entra nadie. Se revisa antes de abrir la base. La identidad es el `sub`, nunca el correo | Login: implementado (2.8). Renovación: implementado (2.9) |
| S | Alguien usa un ID token ajeno, o hace que el navegador de otra persona termine su login | El `state`, el `nonce` y el PKCE ante Google son propios de cada login y viven en una sesión HTTP que termina al volver. Un regreso que no se reconoce responde 400 sin redirigir | Implementado (2.7) |
| S | Un enlace abre la app con un código o una ruta para iniciar sesión o ejecutar una acción | Todo enlace externo abre la app en su inicio, sin su ruta ni sus parámetros. El regreso del login solo lo recibe el navegador que la app abrió, y se comprueban la dirección y el `state` antes del canje | Implementado (2.15) |
| E | Alguien cierra sesión sin red y su sesión sigue abierta en el servidor | La app borra los tokens del teléfono e intenta avisar al servidor una sola vez. Riesgo restante: quien ya tuviera una copia del token de renovación puede seguir usándola. Se cierra desde la pantalla Seguridad de otra sesión, o sola a los 15 días del login | Documentado |
| T | Una petición falsifica `Host` o `X-Forwarded-*` para que Google regrese a otra dirección | La dirección sale solo de la configuración | Implementado (2.7) |
| I | Los tokens de Google quedan en memoria | Spring guarda por defecto el cliente autorizado, con el token de acceso; se reemplaza por uno que no guarda nada. El ID token solo se lee durante el regreso | Implementado (2.7) |
| T | Alguien fabrica o altera un JWT | ES256 con llaves en JWKS y `kid`, lista cerrada de algoritmos, validación de `iss`, `aud`, `exp` y `nbf` | Implementado (2.6) |
| T | Alguien confunde al validador: `alg` en `none`, HS256 firmado con la llave pública o un `kid` inventado | Solo ES256. El `kid` elige entre las llaves configuradas; nunca se descarga una ni se usa la que venga en el token ([ADR 0005](adr/0005-llaves-es256-y-rotacion.md)) | Implementado (2.6) |
| S | Se filtra la llave privada y alguien firma tokens de cualquier usuario | Solo en una variable secreta de Render, nunca en el repositorio, en logs ni en el JWKS. Rotación de emergencia sin conservar la llave anterior; las sesiones legítimas renuevan. Si también se expuso la base, se cambian todos los secretos y se borran todas las sesiones ([ADR 0005](adr/0005-llaves-es256-y-rotacion.md)) | Implementado (2.6). La rotación de emergencia tiene guía, pero no se ha ensayado en Render |
| S | Alguien reautentica con otra cuenta de Google para borrar la cuenta de la víctima o crear su token de captura | El `sub` debe ser el del usuario de la sesión, con el `nonce` de esa solicitud. El permiso es de un solo uso, dura 5 minutos y está ligado a la sesión ([RA-04](#ra-04-el-backend-no-puede-probar-que-la-contraseña-se-escribió-de-nuevo)) | Implementado (2.14) |
| S | Con un token robado, alguien inicia la reautenticación y le manda el enlace a la víctima para que la complete | Completar el login no activa nada. El código regresa a la app de la víctima, que no tiene el verificador; el ladrón tiene la sesión y el verificador, pero no el código. Riesgo restante: otro proyecto en Expo Go que reciba el código ([RA-01](#ra-01-regreso-del-login-por-exp-en-producción), [ADR 0006](adr/0006-reautenticacion.md)) | Implementado (2.14) |
| R | Alguien le manda a la víctima un enlace de login con la versión vigente del aviso, para que quede registrada una aceptación que ella no vio | La aceptación se registra solo al canjear el código, que exige el verificador PKCE de quien inició el login. Riesgo restante: la versión la declara la app, así que prueba qué versión declaró, no que se leyó. Si el aviso cambia mientras se ve la bienvenida, la app lo dice antes de abrir Google. Con un token de acceso robado, vigente 15 minutos, alguien también podría aceptar una versión nueva en lugar de la víctima; no queda registro de qué sesión aceptó | Implementado (2.12) |
| E | Alguien usa la API sin aceptar el aviso vigente, por ejemplo con un token sin versión o en una ruta nueva | Toda ruta con token lo exige, salvo una lista cerrada que una prueba compara con el contrato. Solo `demo` exime, nunca la falta de versión ([ADR 0004](adr/0004-emision-propia-de-tokens.md)) | Implementado (2.12) |
| I | El correo de contacto del aviso, que es público, revela quién es el dueño o recibe spam | Cuenta dedicada, en una variable de Render y nunca en el repositorio. Riesgo restante: cualquiera que conozca la dirección del backend puede leerlo | Implementado (2.12) |
| S | Una respuesta alterada hace que la app abra otra dirección para reautenticar | La app solo abre la ruta exacta de reautenticación en la dirección de la API que ya usa, y comprueba la dirección de regreso y el `state` antes del canje | Implementado (2.16) |
| I | El permiso para borrar la cuenta, o el nombre y el correo, quedan guardados en el teléfono | Solo viven en memoria. El Keychain guarda los tokens y si la sesión es un demo | Implementado (2.16) |
| R | La app dice que la cuenta se borró cuando no fue así, o al revés | Solo lo afirma con la respuesta del servidor. Si se pierde, lo dice y permite comprobarlo | Implementado (2.16) |
| E | Quien toma el iPhone desbloqueado cierra las demás sesiones para que su dueño no lo note en otro dispositivo | La app pide el código del iPhone antes de cerrarlas. Riesgo restante: lo comprueba el teléfono, así que no detiene a quien robe un token y llame directo a la API. Un iPhone sin código no lo pide | Implementado (2.18) |
| R | Un ataque contra el login pasa sin dejar rastro | Cada rechazo suma a una métrica por tipo y deja como máximo una línea por minuto y tipo en el log, con cuántos hubo. Nunca dice quién ni con qué. Riesgo restante: nadie recibe una alerta de estos rechazos; el log de Render se revisa a mano. Sentry solo avisa de errores inesperados | Implementado (2.18) |
| S | Alguien entra con Google y no termina el canje, y su nombre y correo quedan guardados sin aceptar el aviso | La purga lo borra desde las 24 horas, cuando ya no tiene códigos ni sesiones ([RA-05](#ra-05-filas-demo-vencidas-que-tardan-en-borrarse)) | Implementado (2.11) |
| R | El usuario niega un inicio de sesión o una revocación | Eventos de seguridad sin datos sensibles, guardados 90 días y visibles en la pantalla Seguridad. Excepción: si alguien nunca aceptó el aviso y se queda sin sesiones, la purga borra su usuario y sus eventos desde las 24 horas, incluso el aviso de un token reutilizado. Los de un demo también se borran con él, desde las 24 horas. | Registro, consulta y purga: implementado (2.11). Reautenticación y cuenta borrada: implementado (2.14). Pantalla: implementado (2.16) |
| I | Un token aparece en una URL, un log o el almacenamiento del teléfono | Nunca en la URL de regreso ni en logs; solo en SecureStore, ligado al servidor que los emitió, y no se pueden restaurar en otro teléfono; el de renovación se guarda como hash. Una prueba falla si la app usa otro almacenamiento o escribe en el log | Backend: implementado (2.9). App: implementado (2.15) |
| I | La IP de una persona queda guardada y revela dónde estuvo | Solo existe en memoria, para los límites. Ninguna tabla, log ni métrica la contiene | Implementado (2.10) |
| I | Un correo, el `sub` de Google o un token llega a los eventos de seguridad o a los logs | La tabla de eventos no tiene esas columnas. Un correo no autorizado solo deja un log sin el correo y una métrica. Pruebas que revisan eventos y logs | Implementado (2.11) |
| D | Intentos masivos de login, canje o renovación | Límites por IP y globales antes de consultar la base, y por sesión en cuanto se conoce. Cuerpos de más de 4 KB, rechazados sin leerlos completos ([ADR 0007](adr/0007-limites-en-memoria.md)) | Login, canje, renovación y rutas con token: implementado (2.10). Demo: implementado (2.13). Reautenticación: implementado (2.14) |
| D | Alguien falsifica `X-Forwarded-For` para evadir el límite por IP o bloquear a otro | Nunca se usa. La IP sale de `CF-Connecting-IP`, que Cloudflare no deja falsificar, y solo en Render. Los límites globales y por sesión no dependen de la IP ([RA-03](#ra-03-límites-por-ip-que-dependen-del-proxy-de-render)) | Implementado (2.10) |
| D | Alguien consulta la base cada pocos minutos con tokens, códigos de login o solicitudes de reautenticación inventados para que Neon no se duerma y se agoten sus horas del mes | La consulta de salud no usa la base. Con datos inventados no hay control: ningún límite razonable lo evita ([RA-03](#ra-03-límites-por-ip-que-dependen-del-proxy-de-render)) | Documentado, sin control |
| D | Muchas conexiones envían un cuerpo muy despacio y ocupan los hilos del servidor | Sin control: Tomcat limita la espera entre lecturas, no la total. Pasa en cualquier ruta, incluso después de responder 401, así que un plazo en el filtro del tamaño no basta. No se midió si el proxy de Render junta el cuerpo antes de reenviarlo | Documentado, sin control |
| D | Dos renovaciones simultáneas del mismo teléfono parecen un reúso y cierran la sesión | La app hace una sola renovación a la vez. Si se pierde la respuesta, hay que entrar de nuevo; no hay periodo de gracia, porque también serviría a un ladrón ([ADR 0004](adr/0004-emision-propia-de-tokens.md)). Antes de renovar, la app espera a que el servidor despierte, para no perder la respuesta | Implementado (2.15) |
| D | Alguien crea usuarios demo en masa, el único alta sin autenticar, para agotar las horas de Neon o la cuota de Gemini | Límite por IP y global, tope de 50 usuarios demo activos y demo sin IA real. Lo que no evitan está en [RA-03](#ra-03-límites-por-ip-que-dependen-del-proxy-de-render) | Límites y tope: implementado (2.13). La IA llega en la Fase 6, que debe respetar la marca `demo` |
| E | Un token de renovación robado mantiene la sesión | Rotación en cada uso; si se reutiliza uno ya rotado, aunque haya vencido, se revoca toda la sesión. Los rotados se conservan mientras viva la sesión ([ADR 0009](adr/0009-purga-sin-sondeo.md)). La sesión termina 15 días después del login, y renovar no la alarga. Solo una sesión renovada por la versión anterior mientras se desplegaba la 2.18 podría durar más; se comprueba una vez en la base. Riesgo restante: si la víctima no vuelve a abrir la app, el ladrón sigue dentro hasta ese día, o hasta que ella cierre esa sesión desde la pantalla Seguridad. Borrar la cuenta o crear un token de captura exige login reciente. DPoP en la Fase 8 | Rotación y reúso: implementado (2.9). Pantalla: implementado (2.16). Duración máxima: implementado (2.18). DPoP: Fase 8 |
| E | El token de una cuenta borrada o de una sesión cerrada sigue sirviendo hasta vencer | Lista en memoria de usuarios y sesiones revocados, revisada en cada petición durante 16 minutos ([ADR 0008](adr/0008-revocacion-en-memoria.md), [RA-02](#ra-02-un-token-revocado-puede-servir-tras-un-reinicio)) | Sesiones: implementado (2.9). Cuentas borradas: implementado (2.14) |

### Cuentas de crédito y tarjetas (Fase 3)

| | Amenaza | Control | Estado |
|---|---|---|---|
| S | Alguien crea o lee cuentas de otra persona | El usuario y la sesión salen solo del token. Cada consulta filtra por usuario, y la base impide que una regla o una tarjeta cuelguen de la cuenta de otro. Repetir el `requestId` de otra persona crea una cuenta propia y no revela la ajena | Implementado (3.3) |
| T | Un reintento o un doble toque crea dos cuentas | Un `requestId` por formulario, único por usuario. Con otros datos responde 409, sin cambiar la cuenta | Implementado (3.3) |
| I | Alguien escribe el número completo o la vigencia en un nombre, el único texto libre | Se rechazan más de 4 dígitos, de cualquier alfabeto o símbolo y aunque estén separados, y las fechas con forma de vigencia (`05/28`, `28/05`, `05--28`). El error dice la regla, nunca el valor. Riesgo restante: lo escrito con letras (`mayo 28`, `05x28`), una vigencia sin separador (`0528`), que parece una terminación, y números repartidos entre varios nombres | Implementado (3.3) |
| I | Un monto, un nombre o una terminación llega a los logs, también al leer un cuerpo mal formado | Los objetos no imprimen sus campos y los errores no llevan mensaje. Una prueba manda valores inválidos en cada campo y revisa la respuesta y el log | Implementado (3.3) |
| D | Alguien llena la base con cuentas | 10 cuentas por usuario y 20 tarjetas por cuenta, contadas con el usuario bloqueado para que las altas simultáneas no pasen del máximo. Cuerpos de más de 4 KB, rechazados en todas las rutas | Implementado (3.3) |
| S | Alguien edita, archiva o borra una cuenta o una tarjeta ajena, o la nombra desde su propia cuenta | Cada consulta filtra por usuario, y antes de cambiar una tarjeta se comprueba que sea de esa cuenta. Lo ajeno responde el mismo 404 que lo desconocido, también como tarjeta por reemplazar. Cada operación tiene su ataque en `IsolationTests` | Implementado (3.4) |
| T | Alguien con un token de acceso robado borra las cuentas y tarjetas sin movimientos, o archiva el resto | Sin control propio: el token dura 15 minutos. Se pierde la configuración, nunca el historial. No se pide un login reciente, como sí se hace al borrar la cuenta de usuario | Documentado, riesgo restante |
| T | Dos ediciones a la vez, y una borra la otra sin avisar | Cada cambio dice qué versión de la cuenta vio la persona, y sube la de la cuenta y sus tarjetas. Con el usuario bloqueado, la segunda recibe 409, y la app muestra los valores actuales | Implementado (3.4) |
| R | Se pierde el historial al borrar una cuenta o una tarjeta con movimientos | `cards` pregunta por los movimientos con el usuario ya bloqueado, y responde 409. Registrar una compra bloquea al mismo usuario, así que una compra y un borrado simultáneos nunca dejan un movimiento sin cuenta | Implementado (3.4 y 3.5) |
| E | Un alta o un cambio simultáneo al borrado de la cuenta deja datos sin dueño | Cada escritura bloquea la fila del usuario antes de escribir ([ADR 0011](adr/0011-borrado-de-cuenta-entre-modulos.md)) | Implementado (3.3 y 3.4) |

### Compras a mano (Fase 3)

| | Amenaza | Control | Estado |
|---|---|---|---|
| S | Alguien registra una compra en la cuenta o con la tarjeta de otra persona | `cards` busca la cuenta solo entre las del usuario del token, y la tarjeta solo dentro de esa cuenta. Lo ajeno responde el mismo 404 que lo desconocido. Tiene su ataque en `IsolationTests` | Implementado (3.5) |
| S | Alguien deduce el gasto de otra persona por los totales | La suma y la última tarjeta usada filtran por el usuario del token, y las pruebas comparan las respuestas de dos usuarios | Implementado (3.5) |
| T | Un reintento o un doble toque duplica el gasto | Un `requestId` por formulario, único por usuario también en la base. Con otros datos responde 409 y no cambia lo guardado. Repetir el `requestId` de otra persona registra una compra propia y no revela la ajena | Implementado (3.5) |
| T | Una fecha futura o anterior a la cuenta altera un corte | El servidor calcula hoy en la Ciudad de México y rechaza lo que quede fuera, diga lo que diga el teléfono | Implementado (3.5) |
| I | Alguien pega su número de tarjeta en el comercio | Se rechazan 13 dígitos o más, de cualquier alfabeto y aunque estén separados. Son más que en el nombre de una cuenta, porque un comercio puede llevar su número de sucursal. El error dice la regla, nunca el valor. Riesgo restante: una fecha de vencimiento, un CVV, una terminación o un número escrito con letras sí pasan | Implementado (3.5) |
| I | Un monto o un comercio llega a los logs o a un evento | Los objetos no imprimen sus campos, los errores no llevan mensaje y ningún evento lleva datos de la compra. Una prueba manda valores inválidos y revisa la respuesta y el log | Implementado (3.5) |
| D | Alguien llena la base con compras | 200 por usuario y día, contadas con el usuario bloqueado para que las simultáneas no pasen del máximo. Un demo guarda 200 en total, con los que trae al empezar: 50 demos activos suman 10,000 filas como máximo, que se borran al purgarlos. Desde la 3.6, borrar una compra devuelve su lugar: las filas guardadas siguen acotadas, y las escrituras solo las frena el límite de peticiones por sesión | Implementado (3.5). Total del demo: implementado (3.10) |
| D | Una fecha muy lejana hace recorrer millones de meses y ocupa las 5 conexiones de la base | Las fechas futuras se rechazan antes de buscar su periodo. Una prueba manda la mayor fecha que Java acepta. Lo halló `security` antes de publicar la ruta | Implementado (3.5) |
| E | Una compra simultánea al borrado de la cuenta deja datos sin dueño | Bloquea la fila del usuario antes de escribir. `transactions` borra lo suyo con el mismo evento que los demás módulos ([ADR 0011](adr/0011-borrado-de-cuenta-entre-modulos.md)) | Implementado (3.5) |
| S | Alguien lista, lee, edita o borra una compra ajena, o mueve la suya a la cuenta o la tarjeta de otra persona | Cada consulta filtra por el usuario del token, y la cuenta y la tarjeta se buscan solo entre las suyas. Lo ajeno responde el mismo 404 que lo desconocido, también como filtro. Cada operación tiene su ataque en `IsolationTests` | Implementado (3.6) |
| T | Dos ediciones a la vez, o una edición y un borrado, y una pisa a la otra sin avisar | Cada cambio dice qué versión vio la persona. Con el usuario bloqueado, el segundo recibe 409, y la app muestra los valores actuales | Implementado (3.6) |
| T | Alguien con un token de acceso robado borra compras para siempre, o las cambia | Sin control propio para el borrado: el token dura 15 minutos. No se pide un login reciente, igual que al borrar una cuenta de crédito. El máximo de 15 ediciones no lo frena: borrar una compra editada devuelve las suyas | Documentado, riesgo restante |
| R | No se sabe qué cambió en una compra | Cada edición guarda el campo, el valor anterior, el nuevo y la fecha, en la misma transacción. Al borrar la compra se borra también su historial, como promete el aviso de privacidad | Implementado (3.6) |
| I | Un filtro inválido, que podría ser el número de una tarjeta, se repite en el error | Spring repite el valor de un parámetro que no puede leer. Estas rutas responden sin él, y una prueba lo revisa. Las direcciones solo llevan identificadores, el número de corte y la categoría, nunca un monto ni un comercio. Riesgo restante: el cursor de la página siguiente lleva la fecha de una compra y el momento en que se registró | Implementado (3.6) |
| D | Alguien llena la base con historial, o pide listas enormes | 15 ediciones al día por usuario, decididas por el dueño y contadas con el usuario bloqueado. La lista responde de 100 en 100, salvo las mensualidades de compras anteriores (ver Fase 4), y un número de corte que no existe se rechaza sin recorrer nada. Riesgo aceptado por el dueño: borrar una compra editada devuelve sus ediciones de ese día, pero también quita sus filas | Implementado (3.6) |
| S | Alguien registra la devolución de una compra ajena, o la ve desde su detalle | La compra se busca solo entre las del usuario del token, y lo ajeno responde el mismo 404 que lo desconocido. En la base, la llave une cada devolución con una compra del mismo usuario. Tiene su ataque en `IsolationTests` | Implementado (3.7) |
| T | Las devoluciones de una compra suman más que ella, también si llegan a la vez, y el gasto baja de más | Cada escritura bloquea al usuario y vuelve a sumar las devoluciones. Lo mismo al editar cualquiera de las dos. Una devolución sin compra no tiene ese tope: es un dato propio de la persona | Implementado (3.7) |
| T | Un reintento resta dos veces | El mismo `requestId` de las compras, que también compara el tipo y la compra ligada | Implementado (3.7) |
| R | Se borra una compra y sus devoluciones quedan sin explicación | Responde 409 mientras las tenga, y la base también lo impide. Al borrar la cuenta de usuario se borran juntas | Implementado (3.7) |
| D | Las devoluciones se usan para saltarse los máximos del día | Comparten los de las compras: 200 registros y 15 ediciones. Riesgo restante: una compra no tiene un máximo de devoluciones, y su detalle las trae todas. Con 200 al día, una cuenta permitida tardaría un mes en juntar 6,000 | Implementado (3.7) |
| S | Alguien confirma el corte de una cuenta ajena, o mueve una compra ajena | La cuenta y la compra se buscan solo entre las del usuario del token, y lo ajeno responde el mismo 404 que lo desconocido. La llave de `statement_cutoffs` une cada corte con una cuenta del mismo usuario. Cada operación tiene su ataque en `IsolationTests` | Implementado (3.8) |
| T | Dos teléfonos corrigen el mismo corte y uno pisa al otro | Cada cambio dice qué versión de la cuenta vio la persona, con el usuario bloqueado. El segundo recibe 409 | Implementado (3.8) |
| T | Un corte futuro, cruzado con otro o de un periodo abierto altera los totales | Solo se confirma un periodo cerrado, con una fecha anterior a hoy y entre los cortes vecinos. Una corrección que dejaría una compra movida a mano en un periodo que aún no empieza se rechaza completa | Implementado (3.8) |
| R | No queda registro de quién movió una compra de corte | Decidido por el dueño: mover no cambia ningún dato de la compra, así que no va al historial ni cuenta como edición. La app dice cuáles están movidas a mano, y siempre se pueden regresar | Implementado (3.8) |
| I | Una fecha de corte o una compra llega a los logs o a un error | Los objetos no imprimen sus campos y los errores no repiten lo que se mandó. Una prueba manda valores inválidos y revisa la respuesta y el log | Implementado (3.8) |
| R | Alguien con un token de acceso robado cambia cortes o mueve compras | Sin control propio: el token dura 15 minutos, y no se guarda el corte anterior. La persona lo puede corregir con su estado de cuenta | Documentado, riesgo restante |
| D | Un número de periodo o una fecha enormes ocupan el servidor, o alguien llena la base con cortes | El periodo se compara con el abierto antes de calcularlo, y las fechas fuera del periodo se rechazan. Hay una fila por periodo cerrado como máximo, y mover una compra no crea filas. Las escrituras repetidas solo las frena el límite de peticiones por sesión. La respuesta lista 100 movimientos y cuenta los demás | Implementado (3.8) |
| S | Alguien lee el resumen de la cuenta de otra persona | La cuenta se busca solo entre las del usuario del token, y las sumas y las listas vuelven a filtrar por ese usuario. Lo ajeno responde el mismo 404 que lo desconocido. Tiene su ataque en `IsolationTests` | Implementado (3.9) |
| T | Los datos con los que empieza el demo fallan y dejan un usuario a medias, o nadie puede entrar | Se escriben en la misma transacción que crea el usuario y su sesión: o queda todo o nada. Una prueba los crea en cada día de 2026 y 2027, porque los cortes se mueven con los días inhábiles. Riesgo restante: un error en ellos deja el demo sin servicio, aunque no afecta al login | Implementado (3.10) |
| I | Los datos del demo muestran algo de una persona real, o los de un demo aparecen en otro | Son textos y montos fijos e inventados, escritos en el código, y nada se copia de otro usuario. Cada demo recibe sus propias filas, con su UUID. Pruebas entre dos demos y en `IsolationTests` | Implementado (3.10) |
| T | Inicio muestra un límite o un aviso que no corresponde al total | El servidor calcula todo con varias consultas sobre la misma versión de los datos. La app solo muestra el resumen si coincide con el total, el límite, el día y las fechas de la lista de cuentas; si no, vuelve a pedir los dos una vez y después lo dice | Implementado (3.9) |
| I | El resumen o la cuenta que se pidió llegan a los logs o a un error | Los objetos no imprimen sus campos, y una cuenta inválida responde sin repetir lo que se mandó. La dirección solo lleva el identificador | Implementado (3.9) |
| D | Alguien pide el resumen muchas veces | Las listas son de 3 y 10, y las frena el límite de peticiones por sesión. Riesgo restante: la respuesta está acotada, pero la lectura crece con los movimientos de la cuenta. Con 3,000 en una cuenta, las consultas medidas tardaron de 4 a 14 ms en local ([ADR 0016](adr/0016-indices-de-cards-y-transactions.md)) | Implementado (3.9) |

### Meses sin intereses (Fase 4)

| | Amenaza | Control | Estado |
|---|---|---|---|
| S | Alguien pone, cambia o quita los meses de una compra ajena | La compra se busca solo entre las del usuario del token, y lo ajeno responde el mismo 404 que lo desconocido. Las dos operaciones tienen su ataque en `IsolationTests` | Implementado (4.1) |
| T | Dos pantallas suman distinto, o las mensualidades no suman el monto de la compra | Un solo cálculo para la lista, el resumen y las cuentas. Las pruebas comparan los tres totales con las filas que ve la persona, y revisan que cada plazo sume el monto exacto | Implementado (4.1) |
| T | Un plazo inventado o un monto muy pequeño dejan mensualidades en cero o negativas | Solo existen seis plazos, también en la base, y ninguna mensualidad puede ser menor a un centavo. Bajar el monto después cumple la misma regla | Implementado (4.1) |
| T | Dos teléfonos cambian el plazo y uno pisa al otro | Cada cambio dice qué versión vio la persona, con el usuario bloqueado. El segundo recibe 409, y la app descarta lo elegido y muestra los datos actuales | Implementado (4.1 y 4.2) |
| R | No queda registro de qué plazo tenía una compra | Decidido por el dueño: poner meses no es una edición. El monto y la fecha de la compra no cambian, y el plazo se puede corregir siempre | Implementado (4.1) |
| I | Un monto llega a los logs desde el cálculo | Los objetos nuevos con montos o fechas no imprimen sus campos. Los del cálculo tienen su prueba | Implementado (4.1) |
| D | Alguien junta miles de compras a meses y cada lectura las recorre todas | El demo guarda 200 movimientos en total, y una cuenta permitida registra hasta 200 al día. El límite de peticiones por sesión frena las lecturas. Cambiar el plazo no crea filas y no tiene un máximo al día: también lo frena ese límite. Riesgo restante: la lectura crece con las compras a meses, y la primera página trae todas las mensualidades de un corte. Medido con 0.1 CPU: con 2,001 compras a meses, Movimientos tardó 1.8 s y pesó 714 KB, e Inicio unos 2.9 s al abrir la app, porque pide las cuentas y después el resumen ([ADR 0016](adr/0016-indices-de-cards-y-transactions.md)) | Documentado, riesgo restante |

### Captura de notificaciones (Fase 5)

| | Amenaza | Control | Estado |
|---|---|---|---|
| S | Alguien con el token de captura envía compras falsas | Token `cdg_ing_` de 256 bits, guardado como hash, revocable y mostrado una sola vez, sin guardarlo en el teléfono. Crearlo pide un login reciente con Google, y solo hay uno por usuario ([ADR 0017](adr/0017-token-de-captura.md)). La pantalla advierte que no se comparta el token ni el atajo. gitleaks detecta el prefijo. Riesgo restante: no vence, así que sirve hasta que la persona lo revoque | Patrón en gitleaks: implementado (1.2). Token: implementado (5.1) |
| I | El token queda en el portapapeles y lo lee otra app u otro dispositivo | Al copiarlo, la app pide a iOS que no salga del teléfono y que lo borre a los 10 minutos. Riesgo restante: quien lo copie seleccionando el texto no tiene esa protección, y una captura de pantalla lo conserva. La app lo oculta al pasar a otra, para que no quede en la imagen del selector de apps; se comprueba a mano en el iPhone | Implementado (5.1) |
| D | Alguien con un token de acceso robado revoca el token de captura, y las compras dejan de llegar sin aviso | Sin control propio: revocar debe ser inmediato, así que no pide Google. El token de acceso dura 15 minutos, y queda un evento en Seguridad | Documentado, riesgo restante |
| T | Un texto manipulado altera el monto o la tarjeta | Parser por banco; lo que no reconoce queda «Por revisar». Tarjeta no registrada o moneda extranjera sin pesos: «Por revisar». Un monto, una fecha o un texto dudosos nunca se registran solos. El texto no se autentica: quien tenga el token puede inventar uno | Banamex: implementado (5.2). Banorte: implementado (5.4) |
| T | Alguien con el token de captura inventa una cancelación para esconder una compra, o averigua si existe | Es lo único que ese token puede cambiar, y solo con la terminación, el monto y el comercio exactos de una compra única de los 30 días anteriores y sin devoluciones, y con una fecha de los últimos 7 días. La compra sigue visible como cancelada, con su monto. La de otra persona nunca se toca, y tiene su ataque en `IsolationTests`. Hay 30 envíos por token cada 10 minutos. Riesgo restante: la respuesta dice si la compra existía, y una cancelación falsa se corrige borrando la compra y capturándola a mano. Aceptado por el dueño el 1 de enero de 2027 | Implementado (5.4) |
| T | Alguien con el token de captura altera las categorías que la persona eligió, o averigua cuáles son | Una categoría heredada no cuenta como elección, así que ninguna captura cambia lo aprendido. La respuesta no dice la categoría. La búsqueda filtra por usuario, y `IsolationTests` lo comprueba con el mismo comercio. Riesgo restante: una compra falsa recibe la categoría de su comercio y suma en ella hasta que la persona la borre. Solo enseña si la persona le elige categoría | Implementado (5.5) |
| I | El nombre que escribió el banco dura más de 30 días, aunque la persona renombre la compra | Se guarda normalizado con la compra, para reconocer el comercio, y se borra con ella, con la cuenta o con el demo. Nunca es un texto que parezca un número de tarjeta, y no va a logs ni a errores. Riesgo restante: si el comercio es el nombre de una persona, quien obtenga la base lo lee; la app no lo muestra | Implementado (5.5), riesgo restante |
| R | El usuario no reconoce una compra capturada | Se guarda la notificación antes de procesarla, con el movimiento que registró, y su texto se conserva 30 días | Implementado (5.2) |
| I | El texto trae el nombre del usuario o datos de la tarjeta | Se quita el nombre antes de guardar; de la tarjeta solo la terminación. Un texto sin monto, como un código de seguridad, no se guarda. El texto se borra a los 30 días, con la autorización, también si la persona solo captura. Los depósitos y cargos a cuenta de cheques se borran al reconocerlos. Un comercio que parezca un número de tarjeta nunca se guarda fuera del texto. Nunca va a logs, a eventos ni a Sentry, y la respuesta no repite nada. Riesgo restante: un código de seguridad con monto sí se guarda 30 días | Implementado (5.2). Nombre: implementado (5.4). Riesgo restante: un nombre fuera del saludo, o en minúsculas sin salto de línea, no se reconoce en un texto desconocido, y queda 30 días |
| S | Alguien lee, completa o descarta un pendiente ajeno, o completa el suyo en la cuenta o con la tarjeta de otra persona | Cada consulta filtra por el usuario del token de acceso. Lo ajeno responde el mismo 404 que lo desconocido. Las dos operaciones tienen su ataque en `IsolationTests`, y el token de captura no las abre | Implementado (5.3) |
| T | Un pendiente se registra dos veces, o un reenvío revive lo que la persona ya resolvió | El usuario se bloquea, y el identificador de la notificación es el de la solicitud. Lo resuelto se conserva hasta 30 días para reconocer un reenvío. Riesgo restante: completar una compra que ya se capturó a mano la duplica ([ADR 0018](adr/0018-recepcion-de-notificaciones.md)) | Implementado (5.3) |
| I | Quien robe un token de acceso lee el texto de las notificaciones | Solo se entrega el de los pendientes sin monto o sin comercio, y por 30 días como máximo, aunque la limpieza no haya corrido. El token de acceso dura 15 minutos. Los errores no repiten lo enviado. Riesgo restante: en esos 15 minutos puede leer un código de seguridad que traiga un monto, o un comercio que parezca un número de tarjeta | Implementado (5.3) |
| T | Alguien con un token de acceso robado descarta los pendientes, y esas compras dejan de verse | Sin control propio: el token dura 15 minutos. Descartar no se puede deshacer, pero la compra sigue en la app del banco y se puede capturar a mano. Lo que complete con datos falsos se edita o se borra | Documentado, riesgo restante |
| D | Una avalancha de peticiones o el arranque en frío de Render pierden compras | Guardar el texto antes de interpretarlo, en la misma petición; si falla el parser, queda «Por revisar». Límites por IP, por token y global, y 200 guardadas por usuario y día ([ADR 0018](adr/0018-recepcion-de-notificaciones.md)). Riesgo restante: lo que pasa de un límite se pierde, porque Atajos no lo repite, y 4 IP bastan para agotar el global ([RA-03](#ra-03-límites-por-ip-que-dependen-del-proxy-de-render)). El arranque en frío bajó de 109 a 130 s a unos 40 s, y Atajos espera ese tiempo (1.13). En la Fase 5 se repite con el envío real y el teléfono bloqueado | Arranque y Atajos: medidos (1.13). Guardado y límites: implementado (5.2). Envío real: 5.6 |
| E | El token de captura se usa para leer datos, o uno de acceso para capturar | No es un JWT: `CaptureTokenTests` lo manda a cada operación con token del contrato y todas responden 401. La ruta de la captura rechaza un token de acceso o de renovación por su formato, antes de usar la base | Implementado (5.1, 5.2) |

### Categorizador con IA (Fase 6)

| | Amenaza | Control | Estado |
|---|---|---|---|
| S | Una respuesta falsa suplanta a Gemini | TLS con certificados públicos hacia un dominio fijo | Fase 6 |
| T | El nombre de un comercio contiene instrucciones para el modelo (inyección de prompt) | El comercio es dato, nunca instrucción. Salida validada contra un esquema y una lista de categorías. Confianza menor a 0.80: sin categoría. Lo peor que puede pasar es una categoría equivocada; el monto no pasa por la IA | Fase 6 |
| R | No se sabe qué modelo produjo un resultado | Un log por ejecución, con modelo, duración y resultado, sin el comercio | Fase 6 |
| I | El nivel gratuito de Gemini puede usar lo que recibe | Recibe solo el nombre del comercio, sin números largos; el texto de la notificación nunca se envía. Viene apagada: el usuario la activa tras un aviso y puede apagarla. Riesgo restante: algunos comercios llevan el nombre de una persona, y el aviso lo dice | Fase 6 |
| D | Se agota la cuota gratuita | Una consulta por comercio, sin reintentos, con tiempo máximo y límite diario por usuario. Sin IA, la compra se suma y queda sin categoría | Fase 6 |
| E | El modelo modifica datos | El agente no tiene herramientas para escribir; solo devuelve una propuesta validada | Fase 6 |

### Datos guardados

| | Amenaza | Control | Estado |
|---|---|---|---|
| S | Un usuario ve datos de otro (BOLA) | Toda consulta de datos personales filtra por el usuario autenticado. `IsolationTests` exige un ataque entre dos usuarios, y con un demo, para cada operación con token. El demo usa usuarios aislados, que dejan de funcionar a las 24 h ([RA-05](#ra-05-filas-demo-vencidas-que-tardan-en-borrarse)) | Implementado en las rutas que existen (2.17, 3.3 a 3.10, 4.1, 5.1, 5.3). Cada ruta nueva agrega su ataque |
| I | Un usuario demo, que cualquiera puede crear, lee datos reales | El demo es un usuario más, con su propio UUID: aplica el mismo filtro que a todos. Pruebas de demo contra demo y de demo contra un usuario real | Implementado en las rutas que existen (2.13, 2.17, 3.3 a 3.10, 4.1, 5.1, 5.3). Cada ruta nueva agrega su prueba |
| T | La base cambia fuera del control de versiones | Solo migraciones de Flyway, con un rol de migraciones dueño de la base que no crea roles ni bases. La app usa otro rol, que solo se conecta y lee y escribe datos | Flyway: implementado (1.4). Rol: configurado en Neon |
| R | No queda rastro del borrado de una cuenta | Evento de seguridad con `user_id`, sesión y dispositivo nulos, guardado 90 días. Dice que se borró una cuenta y cuándo, no cuál ([ADR 0011](adr/0011-borrado-de-cuenta-entre-modulos.md)) | Implementado (2.14) |
| I | Se filtra la base o sus respaldos | TLS con `sslmode=require` y channel binding. Sin números completos de tarjeta; tokens como hash; texto borrado a los 30 días. Secretos solo en variables de entorno de Render | Configurado en Neon y Render. Datos mínimos: implementado en las cuentas y movimientos (3.3 a 3.8); los de las notificaciones (5.2, 5.3) |
| I | Un error revela valores de la base | Problem Details sin mensajes de excepción; detalles de PostgreSQL y mensajes ocultos en logs ([RP-02](#rp-02-texto-sensible-en-eventos-guardados-o-en-logs)) | Implementado (1.6, 1.7) |
| I | La app envía errores a Sentry sin que la persona lo haya aceptado | No envía nada hasta que el servidor confirma que aceptó la versión 4 del aviso o una posterior, y nunca en el demo. Se comprueba justo antes de cada envío; lo anterior se descarta. Riesgo restante: al recibirlo, Sentry ve la IP del teléfono; se le pide no guardarla, pero puede deducir una ubicación aproximada, como dice el aviso | Implementado (3.11) |
| I | Un error enviado a Sentry lleva datos de una persona | Cada evento se arma con una lista cerrada de campos: tipo del error, lugar en el código, versión, entorno, fecha e identificador. En el backend la librería nunca recibe la excepción; en la app sí, y de ella solo se copian los campos permitidos. Lo que la librería agrega por su cuenta, o reporta de sus propios fallos, se descarta. Una prueba lee los bytes que salen. La app recorta además las rutas del código, que en Expo Go llevan la IP local de la computadora o el nombre de su usuario ([ADR 0015](adr/0015-monitoreo-de-errores.md)) | Implementado (3.11) |
| R | El servidor falla y nadie se entera | Sentry avisa por correo de los errores inesperados en peticiones, al guardar un login, en la purga y en los eventos entre módulos. Riesgo restante: no avisa de los pocos 500 que Spring responde por su cuenta, ni si el servidor está caído, sin memoria o no arranca, ni si Sentry falla | Implementado (3.11) |
| D | Alguien repite un error, o usa el DSN, para agotar los 5,000 avisos gratuitos del mes | El backend envía el mismo error una vez por hora, y su DSN solo está en Render. La app tiene el mismo límite, pero su DSN va dentro de ella y cualquiera que la tenga puede leerlo. Son dos proyectos con la misma cuota. Riesgo restante: quien obtenga el DSN envía directo a Sentry, sin ese límite. Se reemplaza en Sentry. Agotada la cuota, los errores solo quedan en el log de Render; no hay costo | Implementado (3.11) |
| D | Se agotan las horas de cómputo gratuitas de Neon | Sin sondeos constantes; pool sin conexiones inactivas ni keepalive | Implementado (1.6) |
| E | Inyección SQL | Consultas parametrizadas. Los módulos usan `JdbcClient` o `NamedParameterJdbcOperations` con parámetros con nombre, y ningún valor se une al texto del SQL | Implementado en `auth` (2.5 a 2.14, 5.1), `cards` (3.3, 3.4, 3.8), `transactions` (3.5 a 3.10, 4.1, 5.4) e `ingestion` (5.2 a 5.4). Los módulos que faltan se revisan en su fase |
| E | Un fallo en la app daña el esquema | Flyway migra con el rol dueño de la base; la app usa otro rol que solo lee y escribe datos, sin acceso al historial de migraciones. Spring Modulith no crea tablas por su cuenta. El arranque falla si el rol de la app no existe. `DatabaseRolesTests` lo comprueba. Riesgo restante: Flyway corre al arrancar, así que la contraseña del rol de migraciones está en el proceso de la app; quien ejecute código ahí obtiene ese rol, que solo es dueño de esta base y no pertenece a `neon_superuser` | Implementado (1.13); en Neon, al configurar el rol |

### Desarrollo y cadena de suministro

| | Amenaza | Control | Estado |
|---|---|---|---|
| S | Un issue o comentario ajeno da instrucciones a un agente | Permisos por agente y confirmación antes de publicar ([RP-01](#rp-01-instrucciones-maliciosas-dirigidas-a-los-agentes-de-desarrollo)) | Implementado (1.3) |
| T | Una dependencia, acción o imagen comprometida | Acciones por SHA, imágenes por digest, lockfiles, espera de 7 días en Dependabot y CodeQL ([RP-04](#rp-04-dependencias-acciones-o-imágenes-comprometidas)) | Implementado (1.10) |
| R | No se sabe quién cambió `main` | Solo por PR con checks obligatorios, con su historial en GitHub. Los commits no están firmados, así que no prueban su autoría | Implementado (1.2), sin firma |
| I | Se publica un secreto o un dato real | gitleaks antes de cada push y en CI; escaneo y bloqueo de secretos de GitHub; regla de datos inventados en `CLAUDE.md` | Implementado (1.2) |
| T | Con la llave robada de la App de versiones, alguien abre un PR, espera a que pase CI y lo fusiona sin el dueño; Render lo despliega | La App solo está instalada en este repositorio, con permisos de contenido, PR e issues, sin `workflows`. Sus tokens duran una hora y la llave se rota cada año. La llave vive en un environment que solo acepta `main`. Solo el dueño puede actualizar `main`, y las etiquetas `v*` no se pueden mover ni borrar | Implementado (1.12) |
| I | Se roba el token de SonarQube Cloud | Job separado y limpio ([RP-03](#rp-03-robo-de-sonar_token-en-ci)) | Implementado (1.9) |
| I | El backend se abre a la red local con `BACKEND_BIND`, por HTTP sin TLS | Cerrado por defecto y solo el puerto del backend; sin un token solo responden la consulta de salud, las llaves públicas, el aviso de privacidad con su correo de contacto, las tres rutas del login (inicio, regreso y canje), el inicio de la reautenticación, la renovación y el demo. Con el login apagado, las rutas del login no consultan la base; las otras dos sí. Desde la Fase 2, el login se prueba con el backend desplegado o un túnel HTTPS, nunca por la red local | Implementado (1.8); regla para la Fase 2 |
| E | Un cambio llega a producción sin revisión | Render despliega `main` solo después de CI; `main` exige PR y 12 checks, y solo el dueño la actualiza. Cuatro de esos checks se omiten, y cuentan como aprobados, cuando el cambio no puede romperlos: lo decide el script de `main`, no el del PR, solo si el PR va hacia `main`, y ante cualquier duda corren todos. Cada cambio en `main` los corre completos antes del despliegue. Un PR que edite los workflows todavía podría omitirlos; lo frena la revisión del dueño | Implementado (1.2 a 1.12, 3.11) |


## Riesgos aceptados

### RA-01: regreso del login por `exp://` en producción

- **Estado:** aceptado por el dueño el 19 de diciembre de 2026, mientras la app se distribuya con Expo Go.
- **Riesgo:** `exp://` pertenece a Expo Go, no a esta app. Otro proyecto abierto en Expo Go podría recibir el código de regreso.
- **Controles obligatorios:**
  - Lista de URL exactas, sin comodines ni prefijos.
  - PKCE obligatorio: el código no sirve sin el verificador.
  - Código de un solo uso, con vigencia de 60 segundos y guardado como hash.
  - Ningún token en la URL de regreso.
- **Riesgo restante:** PKCE protege un código interceptado, pero no impide que un proyecto malicioso inicie su propio login e imite a la app. **En la reautenticación tampoco protege** si el ladrón es quien la inició: con un token de acceso robado pide una solicitud con su propio verificador, convence a la víctima de completar el login, y un proyecto malicioso en su Expo Go le pasa el código. En menos de 60 segundos podría borrar la cuenta o, desde la tarea 5.1, crear un token de captura. Ese token reemplaza al de la víctima, sigue sirviendo aunque se cierren todas las sesiones y permitirá registrar compras falsas, no leer nada, hasta que alguien lo revoque. Quedan los eventos en Seguridad y el cambio en «Conectar Atajos». Exige las tres cosas a la vez: el token robado, el proyecto malicioso y la cooperación de la víctima.
- **Se elimina cuando:** exista compilación nativa. Entonces se retira `exp://` y se acepta solo el esquema propio.
- **Verificación:** `GoogleLoginTests` cubre la URL no listada, el verificador ausente o incorrecto, el método `plain`, el código vencido y el reutilizado, también a la vez.

### RA-02: un token revocado puede servir tras un reinicio

- **Estado:** aceptado por el dueño el 21 de diciembre de 2026, al elegir la lista en memoria.
- **Riesgo:** la lista de revocación vive en memoria. Si el backend se reinicia justo después de cerrar una sesión o borrar una cuenta, su token de acceso puede servir **hasta 15 minutos y 30 segundos** desde que se emitió: 15 minutos de vigencia y 30 segundos de tolerancia de reloj. En un despliegue pasa lo mismo, porque la versión nueva no conoce lo que revocó la anterior. Quitar un correo de la lista autorizada tiene la misma ventana, porque se comprueba al renovar. Un código de login emitido justo antes del cambio la alarga hasta 60 segundos, porque el canje no revisa la lista.
- **Controles:**
  - La renovación consulta la base, así que esa sesión nunca obtiene otro token.
  - Ver y cerrar sesiones, ver los eventos de seguridad, ver el perfil y aceptar el aviso también consultan la base. Un token robado de una sesión cerrada no puede cerrar las legítimas, y al intentarlo vuelve a la lista.
  - Borrar la cuenta y crear un token de captura exigen además un permiso de reautenticación, que se guarda en la base. Pedirlo, canjearlo y usarlo comprueban en la base que la sesión siga abierta. La base impide además que un permiso mezcle la sesión de otro usuario, y lo borra con su sesión.
  - Los demás módulos comprueban lo mismo con `CurrentSessions` antes de leer o escribir (tarea 3.3). Ese token no puede leer los datos de una cuenta borrada que aún esperen su limpieza, ni crear filas huérfanas ([ADR 0011](adr/0011-borrado-de-cuenta-entre-modulos.md)).
- **Riesgo restante:** ninguna ruta actual entrega ni cambia datos con ese token. Una ruta nueva que olvide la comprobación sí lo permitiría durante esa ventana; se revisa en cada PR.
- **Se elimina cuando:** la revocación se comparta entre reinicios, por ejemplo al consultar la base ([ADR 0008](adr/0008-revocacion-en-memoria.md)).
- **Verificación:** `SessionTests` y `AccessTokenTests`: una sesión revocada se rechaza en la siguiente petición, también durante los 30 segundos de tolerancia, y tras un reinicio no puede administrar las demás. `AuthSchemaTests` y `AccountDeletionTests` cubren el permiso, y `CreditAccountTests` y `AccountChangeTests`, las cuentas de crédito, y `PendingTests`, las notificaciones por revisar, y `TransactionTests`, `TransactionEditTests`, `RefundTests` y `CutoffTests`, las compras, las devoluciones y los cortes confirmados.

### RA-03: límites por IP que dependen del proxy de Render

- **Estado:** aceptado por el dueño el 21 de diciembre de 2026, al elegir los límites en memoria. El 22 de diciembre pidió documentar aquí el agotamiento de Neon.
- **Riesgo:** el backend solo conoce la IP por lo que agrega el proxy de Render, que podría cambiar sin aviso, y el cliente puede mandar valores falsos. Además, los contadores se reinician en cada despliegue o despertar del servicio.
- **Controles:**
  - Límites globales y por sesión, que no usan la IP.
  - Tope de 50 usuarios demo activos, contado en la base, que sobrevive a un reinicio.
  - La IP sale de `CF-Connecting-IP`. En la medición de la tarea 2.10, Cloudflare rechazó con 403 a quien lo mandaba falso ([ADR 0007](adr/0007-limites-en-memoria.md)). Si falta, todos comparten el límite de la conexión, que es más estricto.
- **Riesgo restante:** un atacante puede agotar un límite global y dejar fuera a usuarios legítimos mientras dure el ataque. Bastan 6 IP para el inicio de login, el canje o el inicio de reautenticación, y 4 para la renovación o la captura de notificaciones, cuyas compras se pierden mientras tanto; en IPv6, igual número de redes /64, que un solo cliente puede tener. Con 3 altas por hora por IP y 20 en total, 7 IP pueden llenar en unas 2 horas los 50 lugares del demo y dejarlo sin servicio hasta 24 horas. Una sola IP también puede llenarlos, en unas 16 horas, y quien repita las altas cada día puede mantener el demo sin servicio. Mientras el límite del inicio de reautenticación esté agotado, nadie puede borrar su cuenta ni crear un token de captura; revocarlo sí. Personas en la misma red comparten el límite por IP.
- **Riesgo restante, las horas de Neon:** la base se duerme tras 5 minutos sin consultas, y el plan gratuito alcanza para unas 400 horas al mes. Una sola petición cada pocos minutos, con un token, también de captura, un código de login o una solicitud de reautenticación inventados de formato válido, la mantiene despierta y agota el mes en unos 17 días; después nadie puede usar la app hasta el mes siguiente. Desde la tarea 2.13, un desconocido también puede hacerlo con un demo, cuyas peticiones consultan la base durante 24 horas. La solución para los valores inventados sería que los tokens, los códigos y las solicitudes lleven una firma que se compruebe sin consultar la base. Cambia su formato, así que necesita su propia tarea. La consulta de salud, que es pública, no usa la base; si Render duerme, cualquier petición lo arranca y Flyway sí la consulta, una vez por arranque.
- **Se elimina cuando:** Render documente un encabezado que el cliente no pueda alterar, los contadores vivan fuera del proceso y un token, un código o una solicitud inventados se rechacen sin consultar la base.
- **Verificación:** `LimitTests` manda encabezados falsos contra los límites por IP y global, y `GoogleLoginTests` comprueba que fuera de Render no se confía en ninguno. Al pasar el límite, el inicio de login regresa a la app, nunca a una dirección fuera de la lista.

### RA-04: el backend no puede probar que la contraseña se escribió de nuevo

- **Estado:** aceptado por el dueño el 21 de diciembre de 2026, al elegir la opción A de reautenticación.
- **Riesgo:** Google no entrega `auth_time`, así que el backend sabe que hubo un login nuevo para su `nonce`, pero no si alguien escribió la contraseña, la llenó el Llavero de iCloud o el navegador ya tenía una sesión. La sesión efímera la abre la app; un cliente modificado podría omitirla.
- **Controles:**
  - Mismo `sub` que el usuario de la sesión, `nonce` propio e `iat` de menos de 5 minutos.
  - Permiso de un solo uso, vigente 5 minutos, que solo obtiene la app que empezó la solicitud.
  - La reautenticación deja un evento de seguridad. Si después se borra la cuenta, ese evento se va con ella y solo queda el de cuenta borrada, sin identificador.
- **Riesgo restante:** quien tenga el teléfono desbloqueado y pueda usar su Llavero puede reautenticar. Quien robe solo un token de esta app no puede, porque le falta la cuenta de Google.
- **Se elimina cuando:** Google entregue `auth_time` y el backend lo exija.
- **Verificación:** `AccountDeletionTests` cubre otro `sub`, `nonce` distinto, `iat` de 5 minutos, permiso vencido, permiso reutilizado y código canjeado desde otra sesión o sin su verificador. El comportamiento de iOS se probó a mano en la 2.1 y otra vez en la 2.17, contra Render, con el mismo resultado.

### RA-05: filas demo vencidas que tardan en borrarse

- **Estado:** aceptado por el dueño el 21 de diciembre de 2026, al elegir la purga sin sondeo.
- **Riesgo:** no hay tarea programada, para que Neon se suspenda. Las filas de un demo vencido se borran al arrancar o con la siguiente petición que traiga un token de acceso válido y no sea rechazada por el aviso de privacidad, como máximo una vez por hora, así que **pueden durar hasta un día más** con el uso normal. Si nadie usa el servicio, duran hasta que alguien lo despierte. Lo mismo pasa con quien nunca aceptó el aviso, que se borra desde las 24 horas: su fila sí tiene nombre, correo y `sub` de Google ([ADR 0009](adr/0009-purga-sin-sondeo.md)).
- **Controles:**
  - El demo deja de funcionar a las 24 horas exactas: el `exp` de sus tokens no pasa de esa hora y no tienen tolerancia de reloj ([ADR 0004](adr/0004-emision-propia-de-tokens.md)). Sus renovaciones también se rechazan, exista o no la fila.
  - Empieza con dos cuentas y sus compras, inventadas (tarea 3.10), que se borran con él.
  - No guarda correo, nombre ni IP. Sí guarda el modelo del dispositivo, las fechas de uso y los eventos de seguridad, que se borran con el demo. Desde las tareas 3.3 y 3.5 una persona puede escribir sus propias cuentas, tarjetas, compras y devoluciones en el demo: la app le pide usar datos inventados, pero no puede comprobarlo. Se borran al purgar el demo, con el mismo evento que las de una cuenta borrada.
- **Riesgo restante:** ocupan espacio en la base. Los demos vencidos no cuentan para el tope de 50 activos.
- **Se elimina cuando:** el proyecto use una base que no se suspenda y permita una tarea programada ([ADR 0009](adr/0009-purga-sin-sondeo.md)).
- **Verificación:** `PurgeTests` cubre la purga con un reloj inyectado, también contra un login simultáneo. También cubre la del demo, sus cuentas de crédito, sus compras y su evento, y la de quien no terminó el canje. `DemoTests` comprueba que deja de funcionar a las 24 horas exactas.

## Riesgos con controles

### RP-01: instrucciones maliciosas dirigidas a los agentes de desarrollo

- **Estado:** controles aprobados por el dueño el 19 de diciembre de 2026.
- **Riesgo:** el repositorio es público y un issue o comentario ajeno podría contener instrucciones para un agente.
  - `backend`, `mobile` y `qa` necesitan un shell para ejecutar pruebas, y con él pueden escribir fuera de sus carpetas.
  - `cto` y `product` pueden leer archivos locales y escribir issues: podrían publicar datos sin pasar por un PR.
- **Controles:**
  - `security` no tiene shell ni edición. `cto` y `product` solo usan una lista corta de opciones de `gh issue`, que no permite adjuntar archivos ni elegir otro repositorio.
  - Claude Code pide confirmación antes de crear, editar o comentar issues, y niega la lectura de `.env`, llaves y credenciales (`.claude/settings.json`).
  - Todo cambio de código llega por PR, con CI y revisión del dueño. Los issues y comentarios no pasan por ahí.
- **Riesgo restante:** el límite por carpetas evita errores, pero no contiene a un agente que siga instrucciones maliciosas. La confirmación cubre los comandos `gh issue`, no otras vías como `gh api` o `gh pr comment`. Un comando de shell también puede leer un archivo negado sin nombrarlo, por ejemplo desde un script.
- **Verificación:** `.claude/hooks/test_agent_guard.py`, también en CI.

### RP-02: texto sensible en eventos guardados o en logs

- **Estado:** controles implementados en las tareas 1.6 y 3.11.
- **Riesgo:** los eventos entre módulos se guardan en PostgreSQL hasta procesarse. Si llevaran el texto de una notificación, sobreviviría al borrado de 30 días. Un error de la base también podría copiarlo a los logs.
- **Controles:**
  - Los eventos son `record` con campos `UUID`. Las reglas de arquitectura lo comprueban en CI.
  - Los eventos terminados se borran.
  - El detalle de los errores de PostgreSQL, que puede incluir valores de la fila, no se registra.
  - Los mensajes de los errores inesperados en peticiones web se ocultan antes de llegar a los logs y a la respuesta. Se conservan el tipo de error y su ubicación en el código.
  - Si falla un listener, el log dice cuál y el tipo del error, sin su mensaje.
- **Riesgo restante:** un evento que siempre falla queda guardado sin fecha límite, solo con su identificador. No habrá una cola de errores: el dueño la quitó del alcance el 26 de diciembre de 2026. El mensaje principal de PostgreSQL puede citar un valor inválido; validar antes de convertir texto en SQL.
- **Verificación:** `OutboxTests`, `ArchitectureTests`, `ContractTests` y `ErrorReportsTests`.

### RP-03: robo de `SONAR_TOKEN` en CI

- **Estado:** controles implementados en la tarea 1.9.
- **Riesgo:** el token permite publicar análisis en SonarQube Cloud con la cuenta del dueño. Una dependencia comprometida que corra en las pruebas podría robarlo o alterar Maven para robarlo después.
- **Controles:**
  - El análisis corre en otro job, en una máquina limpia y sin la caché de Maven. Solo recibe las clases compiladas y el reporte de cobertura, que son datos y no se ejecutan.
  - Solo el paso del análisis recibe el token. Las acciones están fijadas por SHA y los permisos son de solo lectura.
  - Los PR desde forks y de Dependabot no reciben secretos y omiten el análisis.
- **Riesgo restante:** el job del análisis usa el `pom.xml` y el wrapper de Maven de la rama, así que una rama de este repositorio podría alterarlos. Solo el dueño puede crear ramas aquí. Código malicioso en las pruebas tampoco llega al token, pero podría alterar las clases o el reporte y falsear el resultado del análisis. Las acciones las actualiza Dependabot, así que esos PR se revisan con cuidado (RP-04). El token es personal y caduca; el dueño tiene un recordatorio para renovarlo. Si SonarQube Cloud ofrece en el plan gratuito un token limitado a este proyecto, conviene cambiarlo.
- **Verificación:** revisión del workflow en cada PR que lo cambie.

### RP-04: dependencias, acciones o imágenes comprometidas

- **Estado:** controles implementados en la tarea 1.10.
- **Riesgo:** una versión maliciosa de una librería, una acción de GitHub o una imagen de Docker podría ejecutar código en CI, en el teléfono del dueño o en producción. Render despliega `main` en cuanto pasa CI.
- **Controles:**
  - Las acciones están fijadas por SHA y las imágenes por digest. Las pruebas usan la misma imagen de PostgreSQL que Docker Compose.
  - Los lockfiles de npm fijan versiones con integridad, y `npm ci --ignore-scripts` no ejecuta scripts de instalación. El wrapper de Maven verifica su SHA-256 al descargar Maven, que por eso queda en una capa de la imagen y no en la caché de descargas.
  - Dependabot espera 7 días antes de proponer una versión nueva. Ningún PR se fusiona automáticamente.
  - CodeQL analiza el código y los workflows en cada PR y cada lunes.
- **Riesgo restante:** las actualizaciones de seguridad no esperan esos 7 días. La imagen auxiliar `testcontainers/ryuk` se descarga por etiqueta y accede a Docker durante las pruebas, aunque en ese job no hay secretos. Las dependencias de Maven no están fijadas por hash. Al construir la imagen, sus JAR se guardan en una caché que dura de un build a otro y no se vuelven a comprobar: uno alterado seguiría ahí después de quitar la dependencia. Tras un compromiso hay que borrarla, como explica [CONTRIBUTING](../CONTRIBUTING.md#deployment). Las alertas están en herramientas de compilación y pruebas de la app, ninguna en el código que corre en el teléfono ni en el servidor.
- **Alertas al cerrar la Fase 5**, en enero de 2027. Antes de cerrarla había doce abiertas:
  - **Corregidas:** ocho de `node-forge`, tres de ellas altas, y una de `minimatch`. `node-forge` lo usan las herramientas de Expo para firmar, y ese `minimatch`, el analizador de código. Ninguno llega al teléfono.
  - **Aceptadas por el dueño, abiertas:** tres medias, dos de `minimatch` y una de `glob`, las mismas que al cerrar las fases 2 a 4. Permiten bloquear un proceso, o que un patrón coincida de más, con patrones de archivos preparados para ello; aquí los patrones los escribe el proyecto. Las traen `@expo/fingerprint`, Jest y las herramientas de compilación de Sentry, que no llegan al teléfono. Las últimas versiones de Expo y Jest, y la de Sentry que fija Expo, todavía piden las afectadas, y forzar otra versión mayor podría romperlas. Se revisan al cerrar la Fase 7, o antes si alguna las actualiza.
  - **Descartada como no usada:** una alta, de `plist`, por un fallo en su lector de plist binarios. La versión instalada, 3.1.1, solo lee y escribe XML. Llega por `@expo/cli` → `@expo/config-plugins` → `xcode` → `simple-plist`, y solo se usa al generar la parte de iOS.
  - **Descartada por la regla de GitHub para dependencias de desarrollo:** una alta, de `parse5`, que solo usa Jest.
- **Verificación:** alertas de CodeQL y de Dependabot en la pestaña Security del repositorio.
