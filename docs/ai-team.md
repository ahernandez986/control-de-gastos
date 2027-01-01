# Equipo de agentes: cómo se dirigió el trabajo

Este proyecto lo construye una persona con agentes de Claude Code. El dueño actúa como **Tech Lead**: aprueba planes, decide lo que queda abierto y fusiona cada PR. Ningún agente fusiona ni cambia la protección de `main`.

Este documento registra cómo se trabajó, qué encontraron las revisiones y qué salió mal. Se actualiza al cerrar cada fase.

## Roles

| Rol | Quién | Qué hace |
|---|---|---|
| Tech Lead | El dueño | Aprobó el plan y cada tarea, tomó las decisiones abiertas, probó la app en su iPhone y fusionó cada PR |
| Sesión principal | Claude Code | Planeó como CTO, implementó cada tarea, abrió los PR y corrigió los hallazgos |
| `qa` | Subagente | Revisó cada PR de código contra sus criterios de aceptación |
| `security` | Subagente, solo lectura | Revisó los PR de permisos, datos sensibles, CI y cadena de suministro |
| `designer` | Subagente | Revisa accesibilidad, textos y fidelidad de las pantallas |
| `product` | Subagente | Revisó las pantallas y el aviso de privacidad en las tareas 2.2 y 2.12 |
| `cto`, `backend`, `mobile` | Subagentes | Definidos y probados en la tarea 1.3; todavía sin tareas propias |

Los agentes y sus permisos están en [`.claude/agents/`](../.claude/agents/). El riesgo de que sigan instrucciones maliciosas está en [RP-01](threat-model.md#rp-01-instrucciones-maliciosas-dirigidas-a-los-agentes-de-desarrollo).

## Flujo de cada tarea

1. El dueño aprueba la tarea. La sesión principal lee el issue y la especificación, verifica versiones en la documentación oficial y propone el enfoque.
2. Implementa en una rama y ejecuta todas las pruebas. Si alguna falla, se detiene sin subir nada.
3. Abre el PR. En paralelo corren CI y las revisiones de `qa` y, cuando aplica, `security` o `designer`.
4. Evalúa cada hallazgo, corrige los válidos, explica los que no aplica y publica las revisiones como comentarios del PR.
5. Informa al dueño qué cambió, qué pasó y qué falta. El dueño fusiona y aprueba la siguiente tarea.

## Decisiones del dueño

| Fecha | Decisión |
|---|---|
| 19 dic 2026 | Java 25 y PostgreSQL 18, la misma versión mayor en local, CI y producción |
| 19 dic 2026 | Aceptar `exp://` en producción mientras se use Expo Go, con PKCE y código de 60 s ([RA-01](threat-model.md#ra-01-regreso-del-login-por-exp-en-producción)) |
| 19 dic 2026 | Usar solo ejemplos inventados en la especificación, el código y las pruebas, aunque el dueño mencione datos reales |
| 19 dic 2026 | Adelantar gitleaks a la primera tarea de código, porque el repositorio es público desde el primer push |
| 19 dic 2026 | Proteger `main` con PR y checks obligatorios, sin aprobaciones, porque GitHub no deja aprobar el propio PR |
| 19 dic 2026 | Confirmar antes de que un agente publique issues y negar la lectura de secretos |
| 20 dic 2026 | Abrir el backend a la red local solo cuando el dueño lo active, para probar desde el iPhone |
| 21 dic 2026 | Agregar a los checks obligatorios el cliente de la API, la app y CodeQL |
| 21 dic 2026 | Activar el reporte privado de vulnerabilidades |
| 21 dic 2026 | Versiones con release-please y una App de GitHub propia, con su llave en un environment limitado a `main` |
| 21 dic 2026 | Solo el dueño actualiza `main`; las etiquetas `v*` no se mueven ni se borran; `Release config` pasa a ser obligatorio (12 checks) |
| 21 dic 2026 | Fusionar solo con rebase, para que el CHANGELOG no repita entradas |
| 21 dic 2026 | Separar el rol de migraciones del rol de la app en Neon |
| 21 dic 2026 | Aceptar la prueba de Atajos en el iPhone como cierre del arranque en frío; repetirla en la Fase 5 con el envío real |
| 21 dic 2026 | Fase 2, reautenticación con la opción A: sesión efímera de iOS y login completo con Google, con el mismo `sub` y hace menos de 5 minutos. Si la tarea 2.1 falla, la opción C queda como respaldo |
| 21 dic 2026 | Fase 2: el aviso de privacidad se acepta al completar el login con Google; solo una versión nueva muestra una pantalla explícita |
| 21 dic 2026 | Fase 2: rechazar un aviso nuevo cierra la sesión y ofrece borrar la cuenta |
| 21 dic 2026 | Fase 2: al borrar una cuenta queda un evento con `user_id` nulo durante 90 días |
| 21 dic 2026 | Fase 2: un correo no autorizado solo deja un log sin el correo y una métrica |
| 21 dic 2026 | Fase 2: la IP nunca se guarda |
| 21 dic 2026 | Fase 2: los tokens revocados se rechazan con una lista en memoria |
| 21 dic 2026 | Fase 2: el token de renovación vence a los 30 días del último uso |
| 21 dic 2026 | Fase 2: el demo permite 3 altas por hora por IP y 50 usuarios activos, con estados vacíos hasta la Fase 3 |
| 21 dic 2026 | Fase 2: el dueño da un correo de contacto dedicado en la tarea 2.12 |
| 21 dic 2026 | Fase 2: la reautenticación se prueba contra Render, sin servicios de pago. ngrok, con su dominio fijo gratuito, solo se usa para ensayar; Cloudflare no, porque un nombre fijo exige un dominio propio |
| 21 dic 2026 | Fase 2: la tarea 2.1 va en dos PR, porque Render solo despliega `main`. El primero agrega una página temporal de regreso; el segundo la borra y registra el resultado, que el ADR 0006 cita en la tarea 2.3 |
| 21 dic 2026 | Fase 2: el demo se purga sin un cron de GitHub Actions, y el backend también usa PKCE en su petición a Google |
| 21 dic 2026 | Fase 2: aprobar la excepción temporal a RA-01 de la tarea 2.1 (flujo implícito sin PKCE y regreso a cualquier IP privada de Expo Go), que se retira en su segundo PR |
| 21 dic 2026 | Fase 2: los mockups que faltaban se proponen en Claude Code y no fuera de él, como dice la sección 12 de la especificación. Es una excepción para la tarea 2.2 |
| 21 dic 2026 | Fase 2: el rojo se permite en alertas y en acciones destructivas; "Registrar devolución" pasa al color principal |
| 21 dic 2026 | Fase 2: el botón de Google usa su logo oficial a color, y los campos llevan un borde más oscuro que en los mockups |
| 21 dic 2026 | Fase 2: los ADR 0004 a 0011 se fusionan como Propuesto y se aceptan o reemplazan al cerrar la fase, porque se escriben antes que su código |
| 21 dic 2026 | Fase 2: la lista de revocación dura 16 minutos y no 15, para cubrir los 30 segundos de tolerancia de reloj |
| 21 dic 2026 | Fase 2: la especificación da por decidida la reautenticación con sesión efímera, sin depender de `auth_time` |
| 21 dic 2026 | Fase 2: la purga borra desde las 24 horas a quien nunca aceptó el aviso y no tiene sesiones ni códigos vigentes; casi siempre, alguien que no terminó el login |
| 22 dic 2026 | Fase 2: un verificador PKCE incorrecto gasta el código de login; quien no tiene nombre en Google queda como "Usuario"; Google siempre pide elegir cuenta |
| 22 dic 2026 | Fase 2: `auth` usa `JdbcClient` y no entidades JPA, para que el canje atómico sea un SQL visible |
| 22 dic 2026 | Fase 2: con la configuración de Google incompleta el backend no arranca; sin ninguna variable, arranca con el login apagado |
| 22 dic 2026 | Fase 2: solo se autorizan correos `@gmail.com` por ahora. Con otros, Google advierte que el dueño del correo pudo cambiar |
| 22 dic 2026 | Fase 2: una lista de correos mal escrita impide arrancar; vacía o ausente, arranca y no deja entrar a nadie |
| 22 dic 2026 | Fase 2: la 2.8 entrega solo el backend; el mensaje de cuenta no autorizada llega con la 2.15 y el demo con la 2.13 |
| 22 dic 2026 | Fase 2: ver y cerrar sesiones comprueba en la base que la sesión actual siga abierta |
| 22 dic 2026 | Fase 2: con el login apagado tampoco se renueva; responde 401 sin consultar la base |
| 22 dic 2026 | Fase 2: cada cierre de sesión deja un solo evento, según su causa |
| 22 dic 2026 | Fase 2: las cifras de los límites de intentos, también las del demo y la reautenticación ([ADR 0007](adr/0007-limites-en-memoria.md)) |
| 22 dic 2026 | Fase 2: medir el proxy de Render con un servicio temporal aparte, no con una ruta en producción |
| 22 dic 2026 | Fase 2: documentar que los límites no evitan que se agoten las horas de Neon ([RA-03](threat-model.md#ra-03-límites-por-ip-que-dependen-del-proxy-de-render)) |
| 22 dic 2026 | Fase 2: `/actuator/health` deja de consultar la base, para no gastar las horas de Neon; a cambio, no avisa si la base falla |
| 22 dic 2026 | Fase 2: la purga corre en un solo hilo en segundo plano, y no dentro de la petición que la dispara |
| 22 dic 2026 | Fase 2: la purga bloquea también la identidad del usuario, y solo borra a quien ya no tiene ningún código ni sesión ([ADR 0009](adr/0009-purga-sin-sondeo.md)) |
| 22 dic 2026 | Fase 2: la especificación da por decidido que los eventos no llevan datos sensibles y se conservan 90 días |
| 22 dic 2026 | Fase 2: el aviso de privacidad es general, sin nombre ni domicilio, y el correo de contacto sale de una variable de Render, porque el repositorio es público |
| 22 dic 2026 | Fase 2: el aviso describe desde ahora las notificaciones, las compras y Gemini, para no pedir otra aceptación en cada fase |
| 22 dic 2026 | Fase 2: el demo funciona aunque el login con Google esté apagado, para que quien clone el repositorio pueda probarlo. Con el login apagado, la renovación vuelve a consultar la base, y solo renueva a los demos |
| 22 dic 2026 | Fase 2: el demo se activa en producción al fusionar la 2.13, sin un interruptor, aunque la app no lo muestre hasta la 2.15 |
| 22 dic 2026 | Fase 2: un demo que cierra sesión ocupa su lugar hasta las 24 horas |
| 22 dic 2026 | Fase 2: `reauth/start`, que es pública, acepta 10 intentos por IP y 60 en total cada 10 minutos, aparte del login. La solicitud dura 10 minutos |
| 22 dic 2026 | Fase 2: a quien se le retira el correo todavía puede reautenticarse y borrar su cuenta mientras su token siga vigente |
| 22 dic 2026 | Fase 2: el demo sigue sin aceptar el aviso, aunque guarda el modelo del dispositivo y las fechas de uso. La bienvenida lo explica y muestra el enlace al aviso |
| 22 dic 2026 | Fase 2: la pantalla para leer el aviso y el botón de cerrar sesión se adelantan de la 2.16 a la 2.15 |
| 22 dic 2026 | Fase 2: el botón de Google sigue sus reglas de marca, con la letra Google Sans solo ahí |
| 22 dic 2026 | Fase 2: el token de acceso se guarda en SecureStore junto al de renovación, para no renovar en cada apertura |
| 22 dic 2026 | Fase 2: la pantalla del aviso actualizado no lleva un resumen de los cambios hasta que exista la versión 2 |
| 22 dic 2026 | Fase 2: "No acepto" ofrece cerrar sesión o borrar la cuenta antes de cerrar nada |
| 22 dic 2026 | Fase 2: "Borrar cuenta" no menciona tarjetas ni compras hasta la Fase 3 |
| 23 dic 2026 | Fase 2: la sesión termina 15 días después del login, se use o no. Antes duraba 30 días desde el último uso, sin límite |
| 23 dic 2026 | Fase 2: reutilizar un código de login con su verificador cierra la sesión que abrió |
| 23 dic 2026 | Fase 2: cerrar otras sesiones pide el código del iPhone, sin depender de Google. El servidor no lo comprueba, y se registra como cumplido en parte |
| 23 dic 2026 | Fase 2: el aviso pasa a la versión 2 sin un resumen de los cambios, que se deja para cuando haya más usuarios |
| 23 dic 2026 | Fase 2: la lista de correos, el modo demo, el prefijo `cdg_rt_` y los cuidados del login pasan a **[Decidido]**, y se aceptan los ADR 0004 a 0012 |
| 23 dic 2026 | Fase 2: se aceptan tres alertas medias de Dependabot en herramientas de la app, y se revisan al cerrar la Fase 3 |
| 23 dic 2026 | Plantilla (#85): `iss`, `aud`, el prefijo y los límites se leen de `application.yml`, sin variables en Render y con los mismos valores. Cambia dónde se escriben desde la 2.6 ([ADR 0013](adr/0013-valores-propios-de-cada-app.md)) |
| 23 dic 2026 | Plantilla (#85): repositorio público `expo-spring-login-template`, sin historial de git y sin el demo, que aquí no cambia |
| 23 dic 2026 | Plantilla (#85): probarla con un repositorio privado temporal y un login real en local, sin crear nada en Render ni Neon |
| 23 dic 2026 | Fase 3: Banamex también mueve su corte, al día hábil anterior, y su pago cuenta desde el día nominal. Antes decía que cortaba un día fijo |
| 23 dic 2026 | Fase 3: una cuenta nueva cuenta desde la fecha que elija el usuario, entre el inicio del corte actual y hoy |
| 23 dic 2026 | Fase 3: eliminar un movimiento lo borra para siempre, con su historial |
| 23 dic 2026 | Fase 3: Movimientos muestra una cuenta a la vez, sin buscador de comercio |
| 23 dic 2026 | Fase 3: hasta la Fase 4, las compras a meses se registran completas |
| 23 dic 2026 | Fase 3: el aviso pasa a la versión 3. Suma devoluciones, tipo de tarjeta, cortes confirmados, fecha de inicio e historial de cambios, y deja de mencionar el límite de crédito |
| 24 dic 2026 | Fase 3: una cuenta archivada se puede restaurar. La terminación de una tarjeta solo se corrige sin movimientos; después se reemplaza. El banco y la fecha de inicio quedan fijos |
| 26 dic 2026 | Fase 3: el demo empieza con dos cuentas inventadas, una al 78 % de su límite, y guarda 200 movimientos en total. Su franja dice que los datos son inventados |
| 26 dic 2026 | Fase 3: Sentry con sus datos en Estados Unidos, y el aviso pasa a la versión 4. Los errores de la app irán directo a Sentry, que ve la IP al recibirlos, y el aviso lo dice |
| 26 dic 2026 | Fases 4 a 7: recortar el alcance para tener una app sencilla, agregar un demo web y conservar DPoP en la Fase 8 ([detalle](#alcance-de-las-fases-4-a-8)) |
| 27 dic 2026 | Fase 3: se siguen aceptando las tres alertas medias de Dependabot en herramientas de la app, y se revisan al cerrar la Fase 4 |
| 27 dic 2026 | Fase 3: se acepta el ADR 0014, periodos calculados y numerados |
| 27 dic 2026 | Hasta 15 ediciones al día por usuario, en lugar de 5 |
| 27 dic 2026 | Fase 4: el plazo es una columna de la compra, no una tabla. Poner meses no cuenta como edición ni va al historial |
| 27 dic 2026 | Fase 4: se siguen aceptando las tres alertas medias de Dependabot en herramientas de la app, y se revisan al cerrar la Fase 5 |
| 28 dic 2026 | Fase 5: plan aprobado en seis tareas ([milestone 5](https://github.com/ahernandez986/control-de-gastos/milestone/5)). Lo pendiente vive en `ingestion_events`, y no hay HMAC ni tabla de reglas |
| 28 dic 2026 | Fase 5: un texto sin ningún monto se ignora y no se guarda. Evita la publicidad y los códigos de seguridad; un anuncio con monto sí queda por revisar |
| 28 dic 2026 | Fase 5: el token de captura no vence, y la captura sigue aunque haya un aviso nuevo sin aceptar, salvo que cambie la captura |
| 29 dic 2026 | Fase 5: el dueño comparó las notificaciones con sus movimientos. Falta cerca de 1 de cada 10, por mala señal, y se sigue con la fase: la captura manual cubre lo que no llegue |
| 29 dic 2026 | Fase 5: el token de captura vive en `auth`, con una fila por usuario ([ADR 0017](adr/0017-token-de-captura.md), aceptado ese mismo día). Se agrega `expo-clipboard` para copiarlo |
| 30 dic 2026 | Fase 5: Atajos manda solo el origen y el mensaje. Los depósitos y cargos a cuenta de cheques se borran al reconocerlos. Límites de la captura en el [ADR 0018](adr/0018-recepcion-de-notificaciones.md), propuesto |

## Revisiones y hallazgos

| Tarea | PR | Qué encontraron | Resultado |
|---|---|---|---|
| 1.3 Agentes | #16 | Las pruebas y `qa` hallaron formas de saltarse el filtro de comandos: operadores sin comillas, comentarios, llaves y URL en mayúsculas | Filtro reemplazado por una lista de opciones permitidas |
| 1.3 Permisos | #17 | `security`: los secretos fuera del proyecto seguían legibles | Reglas ampliadas y probadas con archivos falsos |
| 1.5 Arquitectura | #19 | `qa`: seis huecos en las reglas | Seis reglas o casos de prueba nuevos |
| 1.6 Outbox | #20 | `security`: tres formas de guardar o registrar texto a través de eventos. Una prueba pedida por `qa` reveló que Spring Modulith 2.2 no retoma un evento interrumpido durante un reintento | Corregido, con pruebas, y el riesgo registrado como RP-02 |
| 1.7 Contrato | #21 | `security`: el servidor web escribiría en logs los mensajes de los errores. `qa`: huecos en la comparación con el contrato | Mensajes ocultos y pruebas más estrictas |
| 1.8 App | #22 | `designer`: dos problemas de accesibilidad y textos poco claros. `qa`: tres casos menores | Todos corregidos |
| 1.9 Calidad | #23 | `security`: el token de SonarQube Cloud compartía máquina con las pruebas. `qa`: el umbral se saltaba sin datos de cobertura | Análisis en un job aislado; el build falla sin datos |
| 1.10 Dependencias | #24 | `security`: faltaba documentar la cadena de suministro. `qa`: una ruta que dependía de la carpeta de ejecución | RP-04 agregado; ruta corregida |
| 1.11 Documentos | #28 | `security`: una línea revelaba que hubo datos reales y faltaban amenazas (alta de demo, `email_verified`, red local). `qa`: afirmaciones de los ADR que no coincidían con el código | Corregido; segunda revisión de `security` sin hallazgos |
| Mantenimiento | #29 | `qa`: reintentos de Maven y reglas de Dependabot correctos; reintenta cualquier fallo | Aceptado |
| 1.12 Versiones | #30 | `security`: con la llave de la App se podía fusionar en `main` sin el dueño, y el secreto era legible desde los PR. `qa`: la tabla de versiones no coincidía con la configuración | Ruleset, environment y etiquetas protegidas; tabla corregida |
| 1.13 Despliegue | #32, #34, #35 | `qa`: una prueba de privilegios que pasaba con un solo permiso y otra que no reproducía Neon. `security`: la contraseña de migraciones vive en el proceso de la app | Pruebas corregidas; riesgo restante registrado en STRIDE |
| 2.1 Reautenticación | #57 | `qa` y `security`: la página aceptaba cualquier dirección `exp://`. `security`: el experimento se apartaba de PKCE y de la lista exacta de RA-01. CodeQL: el texto de `state` llegaba a la redirección | Solo IP privadas con puerto y dirección reconstruida desde números; excepción temporal aprobada por el dueño y retirada en el segundo PR |
| 2.2 Tema y guía | #60 | `designer` y `qa`: faltaba un tamaño de letra que los mockups usan. `product`: la barra mostraba secciones de la Fase 3 y no se definía Ajustes en el demo. `security`: la bienvenida hacía parecer que el demo acepta el aviso, y el plazo de 5 minutos era inexacto | Tema, mockups y guía corregidos; `product` aprobó las ocho pantallas |
| 2.3 ADR y amenazas | #62 | `security`: el permiso de reautenticación podía activarse con un login que completara la víctima, y borrar los tokens rotados a los 30 días ocultaba un robo. `qa`: el demo seguía hasta 15 minutos después de vencer, y repetir el borrado de la cuenta no podía responder sin error. Ambos: el límite por sesión no puede ir antes de consultar la base | Decisiones corregidas en los ADR y en el modelo de amenazas antes de escribir código |

**Hallazgos descartados, con su razón:**

- **2.2:** `qa` señaló que la app esperaría sin límite si la carga de la letra no termina ni falla. Los archivos van dentro del bundle y `useFonts` informa los errores; un límite de tiempo agregaría código para un caso que no se ha visto.
- **1.9:** `qa` marcó como alto que el umbral de cobertura no estaba probado. Sí lo estaba, en copias con clases sin pruebas, con pruebas parciales y con pruebas completas; `qa` no tenía permiso para ejecutarlas.
- **1.10:** `qa` temía que las reglas de Dependabot bloquearan las actualizaciones de seguridad. La documentación de GitHub indica que las reglas por tipo de actualización no las afectan.
- **1.7:** `security` sugirió cubrir los despachos asíncronos en el filtro de errores. Se pospuso hasta que exista la primera ruta asíncrona.
- **1.12:** `qa` temía que la ruta `$.packages[''].version` cambiara todas las versiones del lockfile. Una simulación con la librería de release-please cambió solo la raíz.

## Errores y retrabajo

Se registran para aprender de ellos, no para ocultarlos.

- **Un commit con una prueba fallando llegó al PR #19.** La protección de `main` impidió fusionarlo. Desde entonces, cada paso que depende de las pruebas corre como script con `set -euo pipefail`.
- **Configuración inválida:** un valor de Hikari con unidades donde Spring esperaba milisegundos impidió arrancar la app en la 1.6. Las pruebas lo detectaron antes de subir nada.
- **Errores en scripts propios:** un `wait` bajo `set -e`, un orden de inicialización en Java y una expresión regular que no aceptaba un comentario. Todos se detectaron antes del push.
- **Fallos externos:** Maven Central limitó las descargas de CI tres veces (HTTP 429). Se agregaron reintentos con espera; cuando el bloqueo dura más, se repite solo ese trabajo.
- **El clasificador de permisos bloqueó dos acciones**: cerrar y reabrir un PR para disparar CI, y descargar `actionlint`. No se intentó otra vía.
- **Una corrección que no existía:** propuse cambiar el mensaje de los commits de fusión para evitar entradas duplicadas en el CHANGELOG, y el dueño lo aprobó. Al aplicarlo, GitHub mostró que la opción ya estaba activa y que ninguna combinación lo evitaba. Se cambió a fusión por rebase.
- **El primer despliegue con roles separados falló**, por el permiso de conexión de Neon y por la caché AOT. Render mantuvo la versión anterior, así que no hubo caída.
- **Una llave privada quedó como variable** en lugar de secreto al configurar el environment. Se detectó al revisarlo sin leer su valor, y la llave se cambió.
- **El directorio temporal de la sesión se borró** mientras corrían mutaciones, y dos quedaron aplicadas en los archivos. Se deshicieron a mano y se verificó; desde entonces cada cambio se guarda en un commit antes de mutarlo.
- **Los mockups se publicaron antes de revisarlos.** El issue de la 2.2 pedía buscar datos reales antes del commit, pero los 8 PNG entraron en el PR #57, en un commit de documentación que no los menciona. Al revisarlos en la 2.2 no había correos ni metadatos, y el dueño confirmó que los datos son inventados. Solo se cambió su nombre de pila por uno inventado; el original sigue en el historial. Desde entonces se revisa la lista de archivos de cada commit, y no solo su mensaje.
- **Excepción a la protección:** el PR #3 se fusionó sin CI, porque era el que agregaba los workflows y GitHub aún no los ejecutaba. Es la única fusión sin checks.

## Métricas de la Fase 1

Del 19 al 21 de diciembre de 2026, 13 tareas.

| Métrica | Valor |
|---|---|
| PR fusionados | 21: 18 del equipo, 1 de Dependabot y 2 de versiones de la App |
| Commits en los PR del equipo | 47 sin contar este, de los cuales 11 son correcciones (`fix:`) |
| Revisiones publicadas en los PR | 31 de agentes, más los análisis de CI |
| Checks obligatorios en `main` | 12 |
| Pruebas | 64 del backend y 21 de la app |
| Versiones | `v0.1.0` y `v0.2.0`, como prerelease |
| Arranque en frío en Render | De 109 a 130 s a unos 40 s |
| Alertas abiertas | 0 de CodeQL y de secretos; 1 alta y 3 medias de Dependabot, todas en herramientas de `mobile/` |

## Métricas de la Fase 2

Del 21 al 23 de diciembre de 2026, 18 tareas.

| Métrica | Valor |
|---|---|
| PR del equipo | 25, contando el de cierre |
| Versiones | 17, de `v0.2.2` a `v0.15.1`, sin contar la de cierre |
| Commits en los PR del equipo | 119 sin contar los del cierre, de los cuales 12 son correcciones (`fix:`) |
| Revisiones publicadas en los PR | 54 de agentes: 24 de `qa`, 23 de `security`, 4 de `designer` y 3 de `product` |
| Checks obligatorios en `main` | 12 |
| Pruebas | 567 del backend y 243 de la app |
| Arranque en frío en Render | Unos 40 s, igual que en la Fase 1 |
| Alertas abiertas | 0 de CodeQL y de secretos; 3 medias de Dependabot, aceptadas en [RP-04](threat-model.md#rp-04-dependencias-acciones-o-imágenes-comprometidas) |

## Métricas de la Fase 3

Del 23 al 27 de diciembre de 2026, 12 tareas.

| Métrica | Valor |
|---|---|
| PR del equipo | 17, contando el de cierre, el arreglo que salió de él y el que recortó el alcance de las fases 4 a 7 |
| Versiones | Una, `v0.18.0`, que se publica al cerrar la fase |
| Commits en los PR del equipo | 88 sin contar los del cierre, de los cuales 17 son correcciones (`fix:`) |
| Revisiones publicadas en los PR | 43 de agentes: 17 de `qa`, 14 de `security`, 7 de `designer` y 5 de `product` |
| Checks obligatorios en `main` | 12 |
| Pruebas | 1,223 del backend y 579 de la app |
| Arranque en frío en Render | Unos 40 s, igual que en las fases 1 y 2 |
| Memoria, con los límites de Render en local | 211 MB de 512 tras 200 peticiones. En la Fase 2 eran 177 |
| Alertas abiertas | 0 de CodeQL y de secretos; 3 medias de Dependabot, aceptadas en [RP-04](threat-model.md#rp-04-dependencias-acciones-o-imágenes-comprometidas) |

## Métricas de la Fase 4

El 27 de diciembre de 2026, 3 tareas.

| Métrica | Valor |
|---|---|
| PR del equipo | 3, contando el de cierre |
| Versiones | Una, `v0.19.0`, que se publica al cerrar la fase |
| Commits en los PR del equipo | 16, de los cuales 3 son correcciones (`fix:`) |
| Revisiones publicadas en los PR | 8 de agentes: 3 de `qa`, 3 de `security` y 2 de `designer` |
| Checks obligatorios en `main` | 12 |
| Pruebas | 1,291 del backend y 618 de la app |
| Arranque en frío en Render | Unos 43 s, dentro de lo medido en las fases 1 a 3 |
| Memoria, con los límites de Render en local | 186 MB de 512 tras 200 peticiones. En la Fase 3 eran 211 |
| Alertas abiertas | 0 de CodeQL y de secretos; 3 medias de Dependabot, aceptadas en [RP-04](threat-model.md#rp-04-dependencias-acciones-o-imágenes-comprometidas) |

## Infraestructura

Configurada por el dueño el 19 de diciembre de 2026. Los secretos viven solo en Render y en GitHub.

| Servicio | Configuración | Razón |
|---|---|---|
| Neon | PostgreSQL 18, plan gratuito, región AWS Ohio. Un rol que es dueño de su base, pero no crea roles ni bases. Conexión directa con TLS y channel binding | Flyway corre al arrancar, y no conviene hacerlo a través de un pooler |
| Render | Servicio web gratuito con Docker, región Ohio, desde `backend/`. Revisa `/actuator/health/liveness`, que no consulta la base | Despliega `main` solo después de que pasa CI. Los previews de PR están apagados porque copiarían la conexión a Neon |
| SonarQube Cloud | Plan gratuito, región EU, análisis automático apagado | El análisis corre en CI con un token que caduca; el dueño tiene un recordatorio para renovarlo |

**Límites gratuitos que condicionan el diseño:** Neon da 100 horas de cómputo al mes y se suspende tras 5 minutos sin actividad, por eso no hay sondeos a la base. Render da 512 MB y 0.1 CPU, y se duerme tras 15 minutos.

### Arranque en frío (tarea 1.13)

El 21 de diciembre de 2026, con el servidor dormido, la verificación de salud tardó **109 s** en responder por HTTPS. Despierto, responde en menos de medio segundo.

Para probar opciones sin desplegar, se reprodujeron los límites de Render en local: contenedor con 0.1 CPU y 512 MB, y PostgreSQL 18 aparte.

| Imagen | Arranque de Spring | Memoria después de 5 peticiones |
|---|---|---|
| Anterior: 75% de heap, opciones por defecto | 224 s | 219 MB |
| Recolector serial y solo el compilador C1 | 99 s | 165 MB |
| Lo anterior más la caché AOT de Java 25 | 55 s | 136 MB |
| Imagen del PR #32: lo anterior con 60% de heap | 59 s | 134 MB |
| Imagen actual (PR #34): heap fijo de 256 MB | 57 s | 135 MB después de 20 peticiones |

La CPU local limitada es más lenta que la de Render, así que las cifras sirven para comparar, no como tiempos reales.

**Hallazgo:** Spring Modulith 2.2 crea su tabla de eventos al arrancar si no se desactiva (`schema-initialization` está activo por defecto). Se descubrió al separar los roles de la base, porque el rol de la app ya no podía crear tablas. Ahora solo Flyway cambia el esquema.

**Primer despliegue con roles separados: dos fallas, sin caída del servicio.** Render mantuvo la versión anterior mientras la nueva no arrancaba.

- **Sin permiso de conexión.** Neon quita `CONNECT` a `PUBLIC` en las bases que crea, así que el rol de la app no podía conectarse. Las pruebas no lo detectaron porque PostgreSQL sí lo permite por defecto. Ahora `afterMigrate.sql` da ese permiso, y la prueba quita `CONNECT` igual que Neon.
- **La caché AOT no se usó.** La JVM de Render ve la memoria de la máquina, no el límite de 512 MB. Con un heap del 60 %, el heap salía tan grande que desactivaba los punteros comprimidos, y la caché grabada con ellos dejó de servir. Se reprodujo en local con un heap de 40 GB. Ahora el heap es fijo, de 256 MB, y una prueba exige que el entrenamiento y la ejecución usen las mismas opciones de la JVM.
- **Arranque sin caché en Render:** en el despliegue fallido, unos 43 s hasta el error de conexión, contra 109 a 130 s de la imagen anterior. La CPU de Render es más rápida que la limitada en local.

**Resultado en Render**, 21 de diciembre de 2026:

| Imagen | Arranque de Spring, según el log | Respuesta con el servidor dormido |
|---|---|---|
| Anterior | 112.7 s, en el despertar que tardó 130 s | 109 s y 130 s, en dos despertares |
| Serial y C1, sin caché (primer despliegue del PR #32, aún con un solo rol) | 39.1 s | No se midió |
| **Actual, con caché AOT** | **24.0 s** | **39.7 s** desde aquí; unos 40 s en Safari y en Atajos desde el iPhone |

Despierto responde en 0.12 a 0.20 s. Los logs ya no muestran errores de la caché. De los 39.7 s, unos 24 s son de Spring y el resto es lo que tarda Render en levantar el contenedor.

**Memoria:** el plan gratuito de Render no muestra métricas de memoria. Con la imagen actual y los mismos límites en local, la app usa 135 MB de 512 MB. El heap está topado en 256 MB, y si se agota la JVM se cierra para que Render la reinicie.

**Base de datos:** el rol de la app, `gastos_runtime`, se creó con SQL y no pertenece a `neon_superuser`. El rol de migraciones, `gastos_app`, tampoco pertenece a `neon_superuser`, no puede crear roles y es dueño de las tablas. La verificación de salud completa, `/actuator/health`, que entonces, a diferencia de la de Render, consultaba la base, respondió `UP` con el rol limitado.

**Pendiente:**

**Atajos aguanta el arranque en frío.** El dueño ejecutó en su iPhone un atajo contra el servidor dormido: esperó unos 40 s y recibió la respuesta. Por eso no hace falta un ping periódico.

**Pendiente para la Fase 5:** repetir la prueba con el envío real de una compra inventada, disparado por una notificación y con el teléfono bloqueado.

## Fase 2

### Reautenticación con sesión efímera (tarea 2.1)

El 21 de diciembre de 2026, el dueño probó en su iPhone, con Expo Go, si `openAuthSessionAsync` con `preferEphemeralSession` obliga a Google a pedir credenciales aunque Safari ya tenga una sesión abierta. Se usó una página temporal del backend que recibía el ID token del flujo implícito y regresaba a la app solo `iat`, `auth_time`, el `nonce` y un hash corto del `sub`. La página, su prueba y la excepción a RA-01 se borraron en el segundo PR de la tarea, y no se registraron valores reales.

| Intento | ngrok (ensayo antes de fusionar) | Render |
|---|---|---|
| Sin sesión efímera (control) | Entró sin pedir contraseña; no regresó a la app porque se quedó en el aviso de ngrok | Entró sin pedir contraseña; `iat` a los 7 s |
| Sesión efímera | Pidió correo y contraseña; `iat` a los 8 s | Pidió correo y contraseña; `iat` a los 39 s |
| Sesión efímera, otra vez | Pidió correo y contraseña; `iat` a los 11 s; mismo `sub` | Pidió correo y contraseña; `iat` a los 8 s; mismo `sub` |

Los segundos se cuentan desde que se abrió el navegador. En los cinco intentos que regresaron a la app, el regreso a Expo Go por `exp://` funcionó y el `nonce` coincidió.

**Resultado: la opción A funciona.** La sesión efímera no comparte cookies con Safari: en los cuatro intentos con sesión efímera, en un iPhone, Google pidió las credenciales, y el `iat` queda muy por debajo de los 5 minutos. El regreso a `exp://` desde una sesión de autenticación funciona en Expo Go, aunque Expo recomienda una compilación nativa.

**Hallazgos:**

- **`auth_time` nunca llegó**, aunque se pidió con el parámetro `claims`. Era lo esperado con la app en modo de prueba. La opción A no depende de él: el backend usará el `iat` de un ID token emitido para su propio `nonce`. El ADR 0006 de la tarea 2.3 lo cita.
- **El backend no puede saber si la contraseña se escribió o la llenó el Llavero de iCloud.** Es el riesgo RA-04, que se agrega en la tarea 2.3.
- **Una cuenta que no es usuario de prueba recibe `access_denied`**, y la app no cambia nada. En un intento el dueño entró con otra cuenta por error.
- **ngrok gratuito muestra su página de aviso en cada sesión efímera**, porque la cookie que la quita no se conserva. Después de tocar "Visit Site", el token sí llega. Sirve para ensayar, no para el uso diario.
- **Limpieza en Google:** el cliente OAuth exclusivo de la prueba se borra al cerrar la tarea, con sus direcciones de regreso.

**Incidente: Render dejó de desplegar `main`.** El último despliegue automático fue a las 14:10 del 21 de diciembre. Las versiones 0.2.0 y 0.2.1 y el PR #57 no se desplegaron, y Render no registró ningún evento: ni un build ni un commit ignorado. Los checks de esos commits pasaron. Con el MCP de Render, autorizado por el dueño, se lanzó un despliegue manual del último commit de `main`, que terminó en menos de 2 minutos. La causa sigue abierta; lo más probable es la conexión de Render con GitHub.

### Contrato de autenticación (tarea 2.4)

El contrato se escribió antes que el código: 18 operaciones que las tareas 2.5 a 2.14 construirán. El dueño aprobó el 21 de diciembre de 2026:

- **Agregar `GET /api/v1/auth/reauth/start`.** El issue pedía devolver una dirección para reautenticar, pero ninguna ruta la recibía. Debe abrirse en el navegador, donde vive la cookie del login.
- **Reautenticar con otra cuenta usa `unauthorized_account`.** La app sabe qué flujo inició, así que la lista de errores sigue teniendo tres valores.
- **Con el login apagado, las rutas de inicio responden 503** con `Retry-After`.
- **El dispositivo se identifica por su modelo**, no por el nombre del teléfono, que suele incluir el de la persona.
- **`snake_case` en la URL y `camelCase` en JSON.**

**Revisiones.** `qa` y `security` no encontraron bloqueantes. Los dos notaron que las rutas con sesión no declaraban el 429 del ADR 0007, y que la prueba de operaciones pendientes chocará con Spring Security en la 2.6. Lo primero se corrigió, con una regla que lo exige; lo segundo quedó explicado en la prueba, que deberá enviar un token válido en lugar de aceptar un 401. La 2.7 debe comprobar aparte las rutas que atiende un filtro.

**Versión del aviso de privacidad.** `qa` notó que el login no decía qué versión vio la persona, así que podía registrarse una que no leyó. El dueño aprobó el 21 de diciembre de 2026 que la app la envíe al iniciar el login. Se registra en el canje del código y solo si sigue siendo la actual; `security` señaló que hacerlo en el regreso de Google permitía fabricar una aceptación con un enlace; si cambió, el login continúa y la app muestra la pantalla de aceptación que ya existe para los avisos nuevos.

### Esquema de autenticación (tarea 2.5)

Una migración crea ocho tablas. La base impone por sí misma las reglas que más importan: un solo token de renovación activo por sesión, hashes de 32 bytes exactos y que una reautenticación no mezcle la sesión de otra persona. El dueño aprobó el 21 de diciembre de 2026:

- **Columnas que el issue no mencionaba.** `login_codes` lleva usuario y sesión. `reauthentication_requests` lleva el hash de su identificador, la dirección de regreso, el `state` y la fecha de uso, porque el navegador llega solo con `request_id`. El nonce se guarda como hash.
- **`refresh_tokens` sin índice por vencimiento**, porque se borran con su sesión. Lo explica el [ADR 0012](adr/0012-indices-de-auth.md), con las mediciones.
- **Sin clases Java todavía.** Llegan con las tareas que las usan; la regla de ArchUnit que separa el dominio de JPA ya existe.
- **Cuatro tablas nuevas en la sección 9 de la especificación.**

**Revisiones.** Ni `qa` ni `security` encontraron bloqueantes. `qa` halló reglas sin prueba: un propósito de código desconocido, las columnas obligatorias y tres índices; ya la tienen. `security` señaló dos casos para tareas posteriores: una persona que no termina el canje queda guardada sin aviso aceptado, y un permiso no usado puede sobrevivir a la revocación de su sesión.

**Hallazgos descartados, con su razón.** Exigir el nombre en la base: Google no garantiza enviarlo, así que el login fallaría; la tarea 2.7 define el valor alterno que pide el contrato. Limitar el largo de `redirect_uri`, `state` y la versión del aviso: la API ya los valida, y repetirlo obligaría a migrar si cambia el contrato.

### Tokens ES256 y rutas protegidas (tarea 2.6)

El backend firma y valida sus tokens, publica las llaves públicas y exige un token en toda ruta, salvo una lista cerrada. Ninguna ruta entrega tokens todavía. El dueño aprobó el 21 de diciembre de 2026:

- **Pasar a la 2.9 la prueba de que la renovación sigue funcionando tras rotar la llave**, porque la renovación aún no existe.
- **`iss` y `aud` con nombres fijos**, sin la dirección de Render. Cada entorno se distingue por su propia llave.
- **Una regla propia en gitleaks.** La configuración por defecto no detectaba una llave privada en formato JWK.

**Hallazgo al leer Spring Security 7.2.1:** su selector acepta un token sin `kid` si la firma corresponde a cualquiera de las llaves. El validador propio lo rechaza.

**Revisiones.** `security` no encontró fallas en el código, pero sí dos en la rotación de emergencia: la llave nueva podía entrar en un entorno aún comprometido, y cambiar las contraseñas de Neon no cierra las conexiones abiertas. Se corrigieron la guía y el ADR 0005. `qa` solo pudo leer, porque se le negó ejecutar Maven; halló dos pruebas faltantes de severidad media y cinco puntos menores, todos corregidos.

**Reglas rotas a propósito.** La sesión principal quitó siete reglas, una por una. Seis hacen fallar alguna prueba; una de ellas, el validador, solo después de corregir la prueba, porque el de Spring también rechazaba el token elegido. La séptima, `STATELESS`, no cambia ninguna respuesta y queda como defensa adicional.

**Arranque.** Con 0.1 CPU y 512 MB en local, en dos rondas: de 57.5 y 56.0 s a 64.5 y 57.8 s, unos 4 s más en promedio. La memoria pasa de 130 a 138 MB.

### Login con Google (tarea 2.7)

El backend completa el login con Google y entrega a la app un código de un solo uso, que se canjea por los tokens de una sesión nueva. En Render sigue apagado hasta la 2.10. El dueño aprobó el enfoque y las tres decisiones del 22 de diciembre de 2026 que están en la tabla de arriba.

**Hallazgos al leer Spring Security 7.2.1 y la documentación de Google:**

- PKCE viene desactivado en la configuración de Google que trae Spring. Se activa de forma explícita.
- La petición del token a Google no tiene un tiempo límite por defecto. Ahora lo tiene.
- El estado "Testing" del proyecto de Google no limita quién entra si solo se piden los permisos básicos. La barrera será la lista de la 2.8.

**Revisiones.** Ni `qa` ni `security` encontraron fallas altas. `security` notó que el canje consultaba la base aun con el login apagado, lo que mantenía despierta a Neon; ya no lo hace. `qa` halló que ninguna prueba exigía que terminara la sesión HTTP, y cinco puntos menores; todos se corrigieron.

**Un error del plan.** La sesión principal afirmó que Spring guarda el ID token en un registro de sesiones OIDC y agregó una pieza para evitarlo. `qa` comprobó que Spring no activa ese registro si nadie lo configura, así que se quitó.

**Lo que hallaron las pruebas.** La primera versión no arrancaba sin servidor web; lo detectó `OutboxTests`. ArchUnit rechazó el cálculo del hash en el dominio, que pasó a un puerto con su adaptador.

**Reglas rotas a propósito.** Diez, en copias del código; todas hacen fallar alguna prueba.

### Lista de correos autorizados (tarea 2.8)

Solo pueden entrar los correos de una variable de entorno. El rechazo ocurre antes de abrir la base: no guarda nada y no despierta a Neon. En Render el login sigue apagado hasta la 2.10. El dueño aprobó el enfoque y las tres decisiones del 22 de diciembre de 2026 que están en la tabla de arriba. La sesión principal había propuesto permitir correos ajenos a Gmail con una advertencia; el dueño prefirió rechazarlos.

**Hallazgo al preparar la lista:** algunos caracteres Unicode se vuelven letras comunes al pasar a minúsculas, como el signo de kelvin, que se vuelve una "k". Por eso solo se comparan direcciones ASCII.

**Revisiones.** Ni `qa` ni `security` encontraron fallas altas o medias. `qa` pidió probar la lista vacía y la inválida con la aplicación arrancando, no solo con la función que la lee. `security` notó que la guía no decía cuánto dura el acceso después de quitar a alguien. Ambos puntos se corrigieron.

**Reglas rotas a propósito.** Catorce, en copias del código; todas hacen fallar alguna prueba.

**Un error de la sesión principal.** Un comando quedó esperando una entrada que nunca llegó y se perdieron 10 minutos sin que corriera ninguna prueba.

### Renovación y cierre de sesiones (tarea 2.9)

El backend renueva sesiones con tokens que rotan, detecta el reúso y permite ver y cerrar sesiones. Una sesión cerrada se rechaza en la siguiente petición, sin consultar la base. No cambiaron el contrato, el esquema ni las dependencias. El dueño aprobó el enfoque y las tres decisiones del 22 de diciembre de 2026 que están en la tabla de arriba.

**Hallazgo al planear:** tras un reinicio, la lista en memoria queda vacía, y un token robado de una sesión ya cerrada habría podido cerrar las legítimas. Por eso esas rutas comprueban la sesión en la base.

**Revisiones.** Ni `qa` ni `security` encontraron fallas altas. `qa` halló una media: la prueba de la lista de sesiones no distinguía el inicio del último uso. También pidió que las pruebas simultáneas coincidieran de verdad; ahora retienen el bloqueo hasta que todas las peticiones esperan. `security` dejó cuatro puntos bajos. Todos se corrigieron, entre ellos:

- Si la base confirma el cierre pero se pierde su respuesta, la sesión también entra a la lista.
- `SECURITY.md` daba por cumplido el requisito V10.4.8 de ASVS, que pide un vencimiento absoluto para el token de renovación. El dueño decidió no tenerlo, así que ahora aparece como no cumplido por decisión.

**Lo que hallaron las pruebas.** La primera versión registraba la lista fuera de la configuración de los tokens, que dejó de arrancar por sí sola; lo detectó `SigningKeysTests`.

**Reglas rotas a propósito.** Veintiuna, en copias del código; todas hacen fallar alguna prueba.

**Una prueba intermitente frenó un despliegue.** `simultaneousFirstLoginsCreateOneUser`, de la 2.7, falló una vez en `main` y Render no desplegó la versión 0.9.0. Repetida en local, falló 13 de 500 veces. El error estaba en el Google inventado de las pruebas: con dos logins a la vez, podía entregar a uno el ID token del otro. El backend lo rechazaba por el `nonce`, como debe. Corregido, pasó 300 de 300.

### Límites de intentos (tarea 2.10)

El inicio de login, el canje, la renovación y las rutas con token de acceso limitan sus intentos en memoria, y las rutas públicas rechazan cuerpos de más de 4 KB. El demo y la reautenticación aplicarán sus cifras cuando existan. El dueño aprobó el enfoque y las decisiones del 22 de diciembre de 2026 que están en la tabla de arriba.

**Medir sin tocar producción.** El issue preveía una ruta temporal y un segundo PR para borrarla. En su lugar, la sesión principal creó en Render un servicio aparte que devolvía sus encabezados, lo midió y lo suspendió. El resultado está en el [ADR 0007](adr/0007-limites-en-memoria.md). El ejemplo de la documentación de Render usa el primer valor de `X-Forwarded-For`, justo el que el cliente puede falsificar.

**Hallazgo al planear:** los límites no evitan que se agoten las horas gratuitas de Neon. El ADR 0007 daba a entender que sí.

**Lo que hallaron las pruebas.** Con un cuerpo mal formado, Tomcat ya había respondido 400 y el filtro intentaba responder otra vez, lo que terminaba en un 500.

**Revisiones.** Ni `qa` ni `security` encontraron fallas altas. `qa` pidió probar el tope de los contadores y el orden en la renovación. `security` corrigió cifras de los documentos: bastan 6 IP para agotar un límite global, no "muchas". También señaló dos riesgos anteriores a esta tarea, confirmados con una prueba y documentados en el [modelo de amenazas](threat-model.md): `/actuator/health` consultaba la base sin token, y un cuerpo enviado muy despacio ocupa un hilo. Por decisión del dueño, lo primero se corrigió en un PR aparte: esa ruta ya no avisa si la base falla.

**Reglas rotas a propósito.** Quince, en copias del código; todas hacen fallar alguna prueba.

**Comprobación en producción.** El 22 de diciembre de 2026 el login se encendió en Render, con un cliente de Google distinto del local. El dueño creó el cliente y guardó su secreto, que no pasó por la conversación. La sesión principal comprobó:

| Prueba | Resultado |
|---|---|
| Cuerpo de más de 4 KB, con y sin longitud declarada | 413 |
| `CF-Connecting-IP` falso | 403, lo rechaza Cloudflare |
| 13 inicios de login; los 12 últimos, con otra IP falsa cada uno en `X-Forwarded-For` y `True-Client-IP` | 10 redirigen a Google y 3 reciben 429 |
| 12 canjes con códigos inventados | 10 reciben 400 y 2 reciben 429 |
| 33 renovaciones con tokens inventados | 30 reciben 401 y 3 reciben 429 |
| Login real del dueño | Un usuario, una identidad y un código de login. Ninguna sesión, porque la app canjea el código desde la 2.15 |

El límite global y el de sesión no se probaron en producción; los cubre `LimitTests`. El plan gratuito de Render no registra cada petición, así que el login real se confirmó contando filas en Neon, sin leer datos personales.

### Eventos de seguridad y purga (tarea 2.11)

La API muestra al usuario sus eventos de los últimos 90 días, y una purga borra lo vencido sin tareas programadas. No cambiaron el contrato, el esquema ni las dependencias. El dueño aprobó el enfoque y las tres decisiones del 22 de diciembre de 2026 que están en la tabla de arriba.

**Hallazgo al planear:** el bloqueo que describía el ADR 0009 terminaba en un interbloqueo con un login simultáneo. Se comprobó en una base desechable antes de escribir código.

**Lo que hallaron las pruebas.** ArchUnit reserva el sufijo `Event` para los eventos entre módulos, y rechazó dos registros con ese nombre.

**Revisiones.** Ni `qa` ni `security` encontraron fallas altas. Ambos señalaron lo mismo como medio: hasta la 2.12 nadie puede aceptar el aviso, así que quien se quede sin sesiones pierde su usuario y sus eventos desde las 24 horas. El plan aprobado ya lo decía; faltaba en el modelo de amenazas y quedaba corto en el ADR 0009. `qa` pidió dos pruebas más, que se agregaron. También notó que una conexión cortada sin aviso podría detener la purga hasta el siguiente arranque; no se corrigió, porque un límite de espera afectaría a toda la aplicación.

**Reglas rotas a propósito.** Diecinueve, en copias del código. Dos no hicieron fallar nada y se corrigieron sus pruebas. Otra sigue sin prueba: la segunda comprobación antes de borrar a un usuario, porque el instante que protege no se puede provocar de forma confiable.

### Aviso de privacidad y su aceptación (tarea 2.12)

El backend sirve el aviso, registra qué versión aceptó cada usuario y, sin la vigente, responde 403 a todo salvo una lista cerrada. No hubo migraciones ni dependencias nuevas. Las pantallas llegan en las tareas 2.15 y 2.16.

**Datos del dueño.** El primer plan pedía su nombre, su ciudad y un correo dentro del texto. El dueño señaló que el repositorio es público, y se cambió: el texto es general y el correo entra al arrancar, desde una variable.

**Plazos comprobados.** Neon, en el plan gratuito, permite restaurar 6 horas y conserva 30 días sus archivos internos, así que el plazo de 30 días de la especificación se sostiene.

**Pendiente antes de invitar a otras personas:** revisar el aviso contra la [ley vigente](https://www.diputados.gob.mx/LeyesBiblio/pdf/LFPDPPP.pdf). Al menos faltan la identidad y el domicilio del responsable (artículo 15), y hay que confirmar que continuar con Google cuenta como consentimiento expreso para datos financieros (artículo 7).

**Reglas rotas a propósito.** Diecisiete, en copias del código. Todas hicieron fallar alguna prueba.

**Revisiones.** Ninguna encontró fallas altas. `product` halló cuatro problemas en el texto del aviso: no decía cuánto duran el perfil y las compras, daba a entender que las notificaciones se eligen una por una, omitía datos de las tarjetas y contradecía la regla de las 24 horas. `qa` pidió probar el canje durante una purga y no responder como aceptado si el usuario ya no existe. `security` señaló que un token robado puede aceptar el aviso por la víctima, y tres líneas desactualizadas del modelo de amenazas. Se corrigió todo antes de publicar la versión 1.

**Hallazgo descartado, con su razón.** `qa` notó que la API podría aceptar la versión como número y no como texto. Significa lo mismo y no abre ningún acceso.

### Modo demo (tarea 2.13)

Cualquiera obtiene un usuario temporal sin cuenta de Google, que deja de funcionar a las 24 horas exactas. No cambiaron el contrato, el esquema ni las dependencias. El dueño aprobó el enfoque y las tres decisiones del 22 de diciembre de 2026 que están en la tabla de arriba.

**Hallazgo al planear:** borrar al demo antes que sus sesiones podía terminar en un interbloqueo con un cierre simultáneo. Se borran las sesiones primero.

**Reglas rotas a propósito.** Quince, en copias del código. Todas hicieron fallar alguna prueba; una de ellas exigió antes una prueba más estricta, la que calcula cuánto esperar cuando no hay lugar.

**Revisiones.** Ni `qa` ni `security` encontraron fallas en el código. `qa` pidió probar que un token reutilizado cierra la sesión también con el login apagado. `security` corrigió tres textos que prometían de más: una sola IP, con paciencia, puede llenar los 50 lugares; el demo sí guarda el modelo del dispositivo y las fechas de uso; y sus eventos no duran 90 días.

### Reautenticación y borrado de cuenta (tarea 2.14)

Borrar la cuenta exige un login reciente con el mismo Google, y elimina todo lo del usuario en una transacción. No cambiaron el esquema ni las dependencias. El contrato solo agrega el 413 a las dos rutas de reautenticación con cuerpo y el 503 a la que la pide. El dueño aprobó el enfoque y las decisiones del 22 de diciembre de 2026 que están en la tabla de arriba.

**Un cambio frente al plan.** El plan bloqueaba sesiones, códigos, identidad y usuario. La identidad pasó antes que los códigos, porque un login la bloquea primero y después inserta un código. Una prueba por cada caso reproduce el choque con otra transacción.

**Reglas rotas a propósito.** Veintitrés, en copias del código. Todas hicieron fallar alguna prueba. Al prepararlas se vio que una prueba no demostraba la revocación en memoria, porque la ruta que usaba también consulta la base; ahora usa una que no la consulta.

**Revisiones.** Ni `qa` ni `security` encontraron fallas en el código. `qa` notó que la prueba de una transacción que falla lo hacía demasiado pronto, así que no demostraba que el usuario no se revoca antes de confirmar; ahora falla justo antes de confirmar. También pidió probar el canje sin verificador y los 90 días del evento sin usuario. `security` corrigió un texto que prometía de más: quien roba un token e inicia la reautenticación tiene la sesión y el verificador, así que lo único que lo detiene es que el código regrese a la app legítima. El caso quedó descrito en RA-01, y la ruta pública nueva, en RA-03.

### Navegación, sesión y bienvenida (tarea 2.15)

La app entra con Google o con el demo, conserva la sesión y separa las pantallas con Expo Router. No cambiaron el backend, el contrato ni la base. El dueño aprobó el enfoque y las cuatro decisiones del 22 de diciembre de 2026 que están en la tabla de arriba.

**Hallazgos al instalar.** Expo eligió versiones publicadas ese mismo día; se volvió a las que tenían casi una semana. Una dependencia del router pedía otra versión de React y se fijó `react-dom` a la del SDK. El router también trae Reanimated y Gesture Handler en versiones distintas a las de Expo Go; se comprobó que el paquete para iOS no las incluye.

**Comprobación visual.** Se compararon los mockups con capturas de una copia web temporal, que no está en el repositorio. Así se vio que la barra cortaba sus etiquetas. La copia no prueba SecureStore, VoiceOver ni el regreso a Expo Go: eso se prueba en el iPhone.

**Reglas rotas a propósito.** Treinta y cuatro, en copias del código. Una no hizo fallar nada, cerrar sesión mientras se renueva tras un 401, y se agregó su prueba.

**Revisiones.** Ninguna encontró fallas altas. `security` halló que, en desarrollo, la app podía mandar los tokens de un servidor a otro; ahora la sesión queda ligada al que la emitió. `qa` y `security` notaron que una petición de una cuenta podía repetirse con los tokens de la siguiente. `security` también pidió no aceptar una versión del aviso distinta de la que ofrecía la pantalla. `qa` vio que una petición no descrita no hacía fallar las pruebas, y que no se podía cancelar mientras el servidor despierta. `designer` halló que VoiceOver leía la barra en inglés y que sus etiquetas no crecían con el texto. Todo se corrigió.

**Hallazgo descartado, con su razón.** Si el Keychain falla al guardar, la app pide entrar de nuevo sin explicar por qué. No hay dónde anotar el motivo, porque lo que falla es ese almacén.

**Alertas después de fusionar.** `react-native-svg` trajo 9 alertas de Dependabot, 2 altas, en `domutils` y `css-what`. No se revisaron las vulnerabilidades de las dependencias nuevas antes de fusionar. Ese código no llega al paquete de iOS. Se corrigió en un PR aparte, forzando `css-select` 7 dentro de esa librería; aplicar estilos a un SVG de prueba dio el mismo resultado antes y después.

**Limitación conocida.** Si el inicio del login responde un error, como demasiados intentos, el navegador muestra la respuesta del servidor sin formato. Al cerrarlo, la app regresa a la bienvenida.

### Aviso, ajustes y seguridad (tarea 2.16)

La app muestra el perfil, las sesiones y la actividad, borra la cuenta y pide aceptar un aviso nuevo. No cambiaron el backend, el contrato, la base ni las dependencias. El dueño aprobó el enfoque y las tres decisiones que están en la tabla de arriba.

**Cómo sabe la app que el aviso cambió.** Compara la versión aceptada con la vigente al abrir y al volver a la app. Si una petición recibe el 403 del aviso, también lo muestra. El servidor es quien lo exige.

**Un borrado sin respuesta.** La app no afirma que la cuenta se borró. Al reintentar, un 401 regresa a la bienvenida, que avisa que es probable que ya no exista.

**Comprobación visual.** Se compararon los mockups con capturas de una copia web temporal, que no está en el repositorio.

**Vulnerabilidades.** `npm audit` marca `parse5` como alta. Solo la usa Jest y no llega a la app.

**Reglas rotas a propósito.** Treinta y tres, en copias del código. Dos no hicieron fallar nada, ambas sobre cuándo sospechar que la cuenta se borró, y se corrigieron sus pruebas.

**Revisiones.** Ninguna encontró fallas altas. `qa` halló que un aviso aceptado en otro dispositivo se volvía a pedir en este, porque su token conserva la versión anterior; ahora se renueva antes de preguntar. También vio que el aviso podía cambiar en pantalla sin decirlo. Las tres notaron que, tras un borrado sin respuesta, la bienvenida podía sugerir un borrado que no ocurrió, y que se podía salir con el gesto mientras se borraba. `designer` pidió distinguir un error de un éxito, adaptar las filas al texto grande y explicar una espera larga. Todo se corrigió.

**Hallazgo descartado, con su razón.** El mockup muestra "Ayer" sin hora. Se conserva la hora, porque ayuda a reconocer un acceso ajeno.

### Aislamiento entre usuarios de punta a punta (tarea 2.17)

Una clase de pruebas, `IsolationTests`, ataca cada operación con token desde otro usuario, y falla si el contrato gana una operación o la base una tabla sin su comprobación. No cambiaron la app, la API, la base ni las dependencias. El dueño aprobó el enfoque y borrar de verdad su cuenta en producción. La lista de operaciones sin construir ya estaba vacía.

**Prueba en el iPhone.** El 22 de diciembre de 2026, con Expo Go contra Render, el dueño entró con Google. Después, con su sesión de Google abierta en Safari, la reautenticación le pidió correo y contraseña, igual que en la 2.1. Borró su cuenta y la app regresó a la bienvenida con su mensaje. En la base quedaron cero filas suyas y un evento de cuenta borrada, sin usuario, sesión ni dispositivo.

**Demo en producción.** Recibió 403 al pedir la reautenticación y al borrar la cuenta, y siguió funcionando.

**Arranque en frío en Render**, versión 0.15.0, tres despertares tras 18 minutos sin peticiones:

| Despertar | Arranque de Spring, según el log | Respuesta con el servidor dormido |
|---|---|---|
| 1 | 26.7 s | 37.6 s |
| 2 | 30.8 s | 57.4 s |
| 3 | 27.1 s | 37.2 s |

En la Fase 1 fueron 24.0 y 39.7 s. El login agregó unos 3 s a Spring, pero la espera normal sigue cerca de 40 s. En el segundo, Render tardó 23 s en levantar el contenedor, contra unos 9 del primero; eso no depende del código.

**Memoria.** En local, con 0.1 CPU, 512 MB, sin swap y el login configurado con valores inventados: 168 MB al arrancar, 172 MB tras tres demos con doce renovaciones y 177 MB tras 200 peticiones, 20 a la vez. El máximo fue de 180 MB, un 35 % del límite. En la Fase 1 eran 135 MB. No se midió un regreso de Google, que necesita una cuenta real.

**Reglas rotas a propósito.** Quince, en copias del código. Todas hicieron fallar alguna prueba.

**Revisiones.** Ni `qa` ni `security` hallaron fugas en la app, pero sí ataques que habrían pasado sin ver una falla: varios no enviaban los datos de la víctima, los dos usuarios se llamaban igual y un caso con demos no enviaba nada. `security` también notó que una tabla sin `user_id` se omitía en silencio. Todo se corrigió, y cinco de las quince reglas rotas salen de esos hallazgos.

### Cierre de la fase (tarea 2.18)

Al comparar cada requisito que faltaba de ASVS 5.0.0 con su texto oficial, algunos no se cumplían. El dueño pidió terminar aquí todo lo del login, antes de convertirlo en una plantilla (issue #85), así que el cierre también cambió código, contrato, base y app.

**Qué cambió en el login.**

- La sesión termina 15 días después de entrar. La migración V4 también acorta las que ya estaban abiertas.
- Un código reutilizado con su verificador cierra la sesión que abrió. Sin el verificador no cierra nada, para que robar el código no baste para sacar a la víctima.
- Cada rechazo suma a una métrica por tipo, y deja como máximo una línea por minuto en el log, sin datos de nadie.
- Con demasiados intentos, el inicio de login regresa a la app con un mensaje. Antes el navegador mostraba JSON.
- Cerrar otras sesiones pide el código del iPhone, con `expo-local-authentication`, la única dependencia nueva.

**Lo que no se pudo cubrir.** Con el login apagado, el servidor no conoce las direcciones de la app, así que el navegador todavía muestra JSON. Lo mismo pasa si la reautenticación supera su límite, porque su dirección está en la base y el límite existe para no consultarla.

**Se deja para después:** rechazar tokens inventados sin consultar la base ([RA-03](threat-model.md#ra-03-límites-por-ip-que-dependen-del-proxy-de-render)), un permiso ligado a una sola acción y el token `cdg_ing_` (Fase 5), DPoP (Fase 8), y la plantilla (#85).

**Reglas rotas a propósito.** Quince, en copias del código o restauradas al terminar. Una no hizo fallar nada, la validación de los segundos de espera que recibe la app, y se agregaron sus casos.

**Revisiones.** Ninguna encontró fallas altas. `qa` y `security` hallaron lo mismo: los rechazos al volver de Google no se contaban y escribían una línea por intento, incluso el de quien reautentica con otra cuenta. Ahora cada uno tiene su tipo, y la métrica `auth.login.unauthorized` pasó a ser uno de ellos. `security` corrigió además una fila de `SECURITY.md` que afirmaba de más. `designer` vio que el error podía quedar fuera de la vista y que "tu dispositivo" se podía entender como el que se cierra; la franja quedó fija arriba y los textos se aclararon.

**Hallazgo aceptado sin código.** Durante el despliegue, la versión anterior todavía podría renovar una sesión con los 30 días de antes. Se comprueba una vez en la base tras el despliegue, porque hoy la app tiene una sola persona usuaria además del demo.

## Plantilla del login (issue #85)

### Valores de cada app en la configuración (primer PR)

`iss`, `aud`, el prefijo del token de renovación y las cifras de los límites pasan del código a `application.yml`, con los mismos valores ([ADR 0013](adr/0013-valores-propios-de-cada-app.md)). Las sesiones abiertas siguen y Render no necesita cambios.

**Revisiones.** Ninguna encontró fallas que bloqueen. `qa` y `security` vieron lo mismo: dos comentarios decían que cambiar el prefijo cierra las sesiones, y en realidad solo impide renovarlas, sin revocar nada. `qa` halló además que un periodo escrito en segundos sin su unidad pasaba la validación y debilitaba el límite, y que una prueba borraba dos límites a la vez. Los tres se corrigieron.

**No se aplicó:** un tope al número de intentos, que `security` propuso como opcional. Subirlo exige acceso a Render, donde ya está la llave de firma, y una prueba fija las cifras aprobadas.

**Reglas rotas a propósito.** Diecinueve, en copias del código. Todas hicieron fallar alguna prueba.

### Identidad de la app en un solo archivo (segundo PR)

El nombre, el logo y los textos de Bienvenida pasan a `mobile/src/identity.ts`. Los colores ya estaban solo en el tema. Se comparó el contenido completo de Bienvenida y Ajustes antes y después: muestran lo mismo. Las pruebas usan esos valores en lugar de repetirlos, así que otra app no tendrá que editarlas.

**Revisiones.** `qa` y `designer` coincidieron en que otra app todavía tendría que editar pruebas: una buscaba los textos como parte de cualquier línea, y habría fallado con un título como "Seguridad"; otra repetía el rojo del tema. También faltaba comprobar que Bienvenida muestra su resumen y sus funciones, y el logo solo admitía iconos de Lucide. Todo se corrigió. El icono de la app y la pantalla de inicio quedan pendientes, para cuando haya una compilación nativa.

### Repositorio plantilla y app de prueba

El login vive ahora también en [expo-spring-login-template](https://github.com/ahernandez986/expo-spring-login-template), público y marcado como plantilla. Se decidió:

- **Plantilla y no librería.** Cada app recibe una copia y la cambia sin romper a otras. A cambio, una corrección de seguridad se copia a mano en cada una, y la guía lo dice.
- **Sin historial de git,** para que cada app empiece limpia.
- **Sin el demo ni los módulos de gastos.** Este repositorio conserva los dos.

Un script cambia los nombres, y un check de CI renombra una copia, corre sus pruebas y la arranca. Así la plantilla no puede romper el script sin que se note.

**App de prueba.** Se creó una app privada y temporal siguiendo solo la guía, con login real desde el iPhone y sin tocar Render ni Neon. El dueño comprobó el rechazo de una cuenta no autorizada, la entrada, la sesión tras cerrar la app y el borrado de la cuenta. La base quedó sin usuarios ni tokens. Todas las pruebas pasaban desde antes, y aun así el login falló dos veces:

- La dirección de la app en `.env` no coincidía, y el backend respondió 400.
- `.env.example` no tenía `AUTH_GOOGLE_CALLBACK_URI`. Docker Compose usó la de `localhost` sin avisar y Google respondió `redirect_uri_mismatch`. **El error venía de este repositorio,** donde no se notó porque el iPhone se probó contra Render. Se corrigió en los dos, con una prueba.

También faltaba explicar para qué sirve el túnel, cómo saber la IP de la computadora y qué no permite GitHub en un repositorio privado gratuito.

**Revisiones.** `qa` encontró antes de la prueba dos fallas altas en el script y la guía: un prefijo como `no`, que YAML lee como falso, rompía el login, y el comando para deshacer podía borrar cambios sin guardar. `security` pidió crear el servicio antes que los secretos, para no guardarlos en una nota. Todo se corrigió.

**Lección.** Las pruebas y las revisiones no sustituyen a una persona que sigue la guía por primera vez. Lo que aún no se ha comprobado así es publicar una app nueva en Render y Neon.

## Alcance de las fases 4 a 8

El 26 de diciembre de 2026, al medir cuánto faltaba, el dueño pidió una app sencilla y revisó con Claude Code el alcance fase por fase. Aprobó cada recorte antes de tocar la especificación. La regla fue quitar opciones y piezas, no exactitud, seguridad ni privacidad.

| Fase | Se quita | Por qué |
|---|---|---|
| 4. MSI | El plazo "Otro", elegir la primera mensualidad, el trato especial de la devolución parcial y las pruebas con PIT | Seis plazos cubren lo habitual, mover la compra ya mueve sus mensualidades y los casos obligatorios prueban el cálculo |
| 5. Captura | Procesamiento asíncrono con reintentos y cola de errores, "posible duplicado", un diseño por cada motivo en "Por revisar", varios tokens de captura y la caché de reglas | Leer un texto corto cabe en la petición. La autorización y la hora con segundos distinguen dos compras iguales |
| 6. IA | El extractor, ocultar datos del texto, mandar a "Por revisar" si falla la IA, los reintentos y la tabla de ejecuciones | El texto de una notificación ya no sale a Gemini. Una compra sin categoría sigue siendo una compra con su monto correcto |
| 7. Portafolio | k6, OpenTelemetry y Grafana, el simulador como página aparte, ZAP como revisión permanente y métricas nuevas de los agentes | Habrá muy pocos usuarios, y Sentry avisa de los errores |

**Se agrega** un demo web en la Fase 7, porque nadie más puede abrir la app con facilidad en Expo Go. El simulador de notificaciones es un botón dentro de él.

**Se conserva** DPoP en la Fase 8. Claude Code propuso pasarlo a la versión 2 y el dueño no lo aceptó.

**Lo que se pierde.** El procesamiento asíncrono y la observabilidad son buenas piezas para mostrar en un portafolio de backend. Se quitan porque esta app no las necesita; el outbox sigue en uso al borrar cuentas.

## Fase 3: tarjetas y movimientos manuales

El dueño pidió primero el plan, con reglas y un ejemplo para cada caso difícil. Lo aprobó el 23 de diciembre de 2026, en 11 tareas ([milestone 3](https://github.com/ahernandez986/control-de-gastos/milestone/3)).

### Cálculo de periodos (tarea 3.1)

El backend calcula a qué periodo pertenece una fecha, cuándo cierra y cuándo se paga, en Java puro ([ADR 0014](adr/0014-periodos-calculados.md)). Todavía ninguna pantalla lo usa.

**Hallazgo al planear.** Al preguntarle por el pago de Banamex, el dueño notó que ese banco tampoco corta siempre el mismo día. La especificación decía lo contrario, y se corrigió antes de escribir código.

**El calendario** sale de los textos de la CNBV en el Diario Oficial. La prensa no coincidía en las fechas de 2027.

**Revisión.** `qa` halló dos fallas medias que las pruebas no veían. Confirmar un corte después de cambiar de día podía saltarse un mes, y cambiar la regla el mismo día de un corte confirmado alteraba un periodo ya cerrado. También señaló tres casos menores: un corte confirmado muy tarde, un calendario publicado después de crear la cuenta y cuándo un periodo es parcial. El último quedó explicado en el ADR y lo demás se corrigió.

En una segunda revisión, `qa` mostró que la primera corrección no bastaba: el resultado dependía de si se confirmaba antes o después de cambiar el día. Se cambió el criterio y se probó además con miles de cuentas y cambios al azar, sin encontrar otra falla.

**Reglas rotas a propósito.** Veinticinco, en copias del código. Tres no hicieron fallar nada al principio, y se agregaron sus pruebas.

### Versión 3 del aviso de privacidad (tarea 3.2)

El aviso describe lo que guardará toda la Fase 3, para pedir una sola aceptación. No cambiaron el contrato, la base ni las pantallas. El dueño aprobó el texto antes de escribirlo.

**Más allá del issue.** También menciona la fecha de inicio de cada cuenta, la terminación de la cuenta y que borrar un movimiento borra su historial, porque las tareas 3.3 a 3.7 dependen de eso.

**Revisiones.** `qa`, `security` y `product` coincidieron en que el primer texto prometía de más: una compra borrada también puede seguir hasta 30 días en los respaldos. Faltaban además dos datos, el corte al que se mueve una compra y la compra de una devolución. `product` notó que las tarjetas con movimientos no se borran y que "cuenta" tenía tres sentidos. El dueño aprobó el texto corregido antes de publicarlo. `qa` halló una regla sin prueba, volver a una versión anterior, y ya la tiene.

**Descartado por ahora.** `security` propuso explicar en el aviso el plazo del demo. La bienvenida ya lo hace; se revisa en la 3.3, cuando el demo pueda guardar datos escritos por la persona. En esa tarea también se actualizan los activos, RA-02 y RA-05 del modelo de amenazas.

**Reglas rotas a propósito.** Seis, y todas se detectaron.

### Crear y ver cuentas de crédito (tarea 3.3)

La primera pantalla de la fase: la pestaña Tarjetas y el alta de una cuenta de Banamex o Banorte, con sus fechas estimadas. El dueño aprobó antes el contrato, las tablas y los textos.

**Decisiones del dueño.** Se pueden agregar varias tarjetas desde el alta, aunque el mockup muestra una. El plazo del demo se explicará en la versión 4 del aviso (tarea 3.11), para no pedir otra aceptación ahora.

**El borrado simultáneo**, pendiente desde el ADR 0011, se resolvió con un bloqueo del usuario en cada escritura. La misma comprobación cierra lo que RA-02 dejaba abierto para la Fase 3.

**Reglas rotas a propósito.** Veintiuna en el backend y trece en la app. Una no se detectó: la pantalla podía llamar parcial a un corte completo. La prueba buscaba un texto demasiado exacto; se corrigió.

**Lo que encontraron las revisiones.**

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa`, `designer` | Tras guardar la primera cuenta, la app podía decir "Aún no tienes cuentas" e invitar a repetir el alta | Una lista vacía se vuelve a pedir y nunca se muestra desactualizada |
| `security` | Un formulario grande en `DELETE`, `PUT` o `PATCH` se leía completo en memoria antes del límite de 4 KB. Existía desde antes | Se apagó ese filtro de Spring, que la API no usa |
| `qa`, `security` | Listar mientras otro teléfono crea una cuenta podía responder 500 | La lista lee una sola vista de los datos |
| `qa`, `security` | Pasaban nombres con `❶❷❸❹❺`, `28/05` o `05--28` | Se rechazan. Lo escrito con letras queda como riesgo restante |
| `qa` | La API aceptaba `"bank": 0` y el día `10.9`, que el contrato prohíbe | Responde 400 en todas las rutas |
| `designer` | Esperar las fechas no se podía cancelar, el segundo paso no se anunciaba y "Adicional" no cabía al elegirla | Corregido |

Catorce de los casos nuevos del backend fallan con el código anterior.

**Descartado por ahora.** Actualizar las fechas al volver del segundo plano y cambiar la lista de días por un calendario se revisan en la 3.5, que trae el selector de fecha. Dos cuentas pueden compartir terminación, como aprobó el dueño.

### Editar, archivar y reemplazar cuentas y tarjetas (tarea 3.4)

Las cuentas y tarjetas se pueden editar, archivar, reemplazar y borrar. El dueño aprobó antes el contrato, la migración V6 y los textos.

**Dos ediciones a la vez.** Cada cuenta lleva una versión, que también cubre sus tarjetas. La segunda edición recibe 409 y la app muestra los valores actuales. Si solo se perdió la respuesta de un cambio, la app lo reconoce al compararlo con lo guardado.

**Los movimientos aún no existen.** `cards` pregunta por ellos con `TransactionHistory`, y hoy `transactions` responde que no hay ninguno. Las pruebas simulan los que harían falta. La 3.5 debe implementarla y probarla sin simulación.

**Reglas rotas a propósito.** Trece en el backend y seis en la app, y todas se detectaron.

**Lo que encontraron las revisiones.**

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa` | Si se perdía una respuesta, la app podía decir "tu cambio no se guardó" cuando sí se había guardado | Distingue un intento anterior, y lo que no pudo comprobar |
| `qa` | Si una compra llegaba mientras se corregía la terminación, la pantalla mostraba la terminación equivocada y no dejaba guardar | Regresa a la terminación guardada |
| `qa` | Las pruebas no distinguían qué tarjeta tenía movimientos, ni cubrían una respuesta perdida en tarjetas | Pruebas nuevas |
| `qa`, `designer` | Archivar, desactivar o reemplazar descartaba lo escrito sin avisar | Pide confirmar |
| `designer` | No se podía salir mientras se calculaban las fechas, y el botón decía "Guardando…" | Corregido |
| `designer` | VoiceOver podía leer "ciento once" en lugar de cada dígito | Corregido |
| `security` | Un token robado puede borrar cuentas sin movimientos | Documentado como riesgo restante |

**Descartado por ahora.** Mostrar el nombre en la confirmación de borrado cambiaría un texto que el dueño aprobó. La franja de avisos sigue fija arriba, como en la 3.3; con letra muy grande se revisa en el iPhone. Una cuenta con 20 tarjetas con movimientos no puede reemplazar ninguna, porque las inactivas cuentan para el máximo.

### Registrar una compra y ver el gasto del corte (tarea 3.5)

Desde el botón "+" se registra una compra, e Inicio muestra cuánto se lleva gastado en el corte. El dueño aprobó antes el contrato, la migración V7, los textos y el máximo de 200 compras al día.

**Entre módulos.** `transactions` guarda las compras y `cards` calcula los cortes. `cards` pregunta cuánto suma cada periodo, y `transactions` pregunta qué días acepta una cuenta. Ninguno lee las tablas del otro.

**El calendario.** `@react-native-community/datetimepicker` es la única dependencia nueva: es la que Expo indica para esta versión y funciona en Expo Go. `npm audit` no empeoró, con 25 alertas antes y 24 después.

**Pendientes de la 3.3, resueltos.** El calendario reemplaza la lista de días al crear una cuenta, y los datos se actualizan al volver a la app.

**Reglas rotas a propósito.** Doce en el backend y doce en la app. Una de la app no se detectó: un reintento podía cambiar de fecha o de tarjeta si los datos se actualizaban en medio. Ya tiene su prueba.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `security` | Una compra con una fecha de millones de años ocupaba el servidor, porque se buscaba su periodo antes de rechazarla. Cinco bastaban para dejar a todos sin base | Se rechaza antes, y una prueba manda la mayor fecha que Java acepta |
| `qa` | Salir después de una respuesta perdida y capturar otra vez duplicaba la compra | Pide confirmar y lo explica |
| `qa`, `designer` | Inicio podía decir "Tu compra se guardó" y "Aún no hay compras" a la vez | Dice que está actualizando, y esa nota solo aparece con datos al día |
| `qa` | "Otra fecha" no hacía nada si la otra cuenta empezó después | Abre el calendario en el primer día posible |
| `qa` | Un error 502 afirmaba que la compra no se guardó | Dice que no se sabe |
| `designer`, `security` | "Hoy" podía ser ayer si el formulario quedó abierto | La fecha se muestra siempre debajo |
| `designer` | Si la cuenta elegida ya no existía, la app ponía otra sola | La persona elige |
| `designer` | VoiceOver no decía por qué se apagaba Guardar, y con letra grande el monto se partía | Corregido; se confirma en el iPhone |
| `security` | Un comercio podía ser un carácter invisible | Se rechaza |

**Descartado por ahora.** Recargar el formulario a medianoche: la fecha ya está a la vista. La franja del demo y el título de Inicio siguen fijos arriba.

### Ver, editar y borrar compras (tarea 3.6)

La pestaña Movimientos muestra las compras de una cuenta en un corte, con filtros por tarjeta y categoría. Desde el detalle se edita o se borra una compra y se ve su historial. El dueño aprobó antes el contrato, la migración V8 y los textos.

**Decisiones del dueño.** Hasta 5 ediciones al día por usuario. Las compras de una cuenta archivada se ven, se editan y se borran, pero ninguna se mueve hacia ella. Conservar las compras movidas a mano pasa a la 3.8, que es la que permite moverlas.

**Sin dependencias nuevas.** El detalle reutiliza el formulario de Nueva compra.

**Reglas rotas a propósito.** Doce en el backend y seis en la app. Una no se detectó: contar las ediciones del día en UTC en lugar de la hora de México. Ya tiene su prueba, igual que dos reglas que `qa` halló sin cubrir: borrar en una cuenta archivada y el orden dentro de un día.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa`, `designer` | Si un corte no cargaba, desaparecían las flechas y no se podía volver | Las flechas y "Quitar filtros" siempre están |
| `qa` | Al volver al corte actual, la lista se quedaba en ese número aunque abriera otro | Sigue al corte abierto |
| `qa` | Salir después de una respuesta perdida decía que el cambio no se guardaría | Dice que no se sabe y carga los datos del servidor |
| `qa` | Un borrado rechazado podía quedar sin mensaje, y un segundo intento podía pisar la edición de otro teléfono | Corregido, con sus pruebas |
| `qa`, `security` | Borrar una compra editada devuelve sus ediciones del día | El dueño lo aceptó: solo afecta a los datos de esa persona. Tiene su prueba |
| `security` | El modelo de amenazas decía de más sobre el límite y las direcciones | Corregido |
| `designer` | "Movimientos" no cabía en la barra de un iPhone pequeño | Más espacio para los nombres; se confirma en el iPhone |
| `designer` | "Ver más" mostraba su error lejos del botón, y VoiceOver no anunciaba el resultado | Corregido |

**Descartado por ahora.** Agrupar los filtros en un solo control: cambia el diseño y se decide al verlo en el iPhone. No hubo capturas de pantalla para `designer`, que revisó el código.

### Devoluciones (tarea 3.7)

Una devolución es otro tipo de movimiento: su monto es positivo y se resta del corte de su propia fecha. Se registra desde el detalle de su compra o desde "+", sin compra. El dueño aprobó antes el contrato, la migración V9 y los textos.

**Decisiones del dueño.** La compra ligada no cambia después de guardar: se borra la devolución y se registra otra. Una cuenta archivada no acepta devoluciones nuevas.

**Sin dependencias nuevas.** El formulario es el de Nueva compra, y los máximos del día son los mismos. `Purchase` pasó a llamarse `Movement` en el dominio, en un commit aparte.

**Reglas rotas a propósito.** Doce en el backend y ocho en la app. Las pruebas detectaron todas.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `designer` | Al guardar una devolución ligada solo lo decía VoiceOver. Si fallaba la recarga, alguien podía registrarla otra vez | Una franja lo dice, también cuando no se pudo actualizar |
| `qa` | Si otro teléfono movía la compra de cuenta, el error pedía reintentar algo que siempre fallaría | Lo explica, carga los datos y pide elegir la tarjeta |
| `qa`, `designer` | "Esta compra tiene devoluciones" seguía en pantalla después de borrarlas | Se quita al actualizar |
| `qa`, `designer` | Una cuenta archivada pedía "elige otra", que no es posible con una compra ligada | Tiene su propio texto |
| `qa`, `designer` | Culpaba a otro dispositivo de un borrado hecho en este, y el botón "+" solo hablaba de compras | Corregido |
| `designer` | VoiceOver leía igual una devolución y una compra en el detalle, y el formulario seguía activo sin nada por devolver | Corregido |
| `security` | Un objeto interno podía imprimir la categoría si alguien lo mandaba a un log | Ya no imprime sus campos |
| `security` | Una compra no tiene un máximo de devoluciones | Riesgo documentado: haría falta un mes para juntar 6,000 |

**Descartado.** Decir "saldo a favor" también con un filtro: ahí se comparan dos montos, y el signo se lee mejor.

### Confirmar el corte real y mover compras (tarea 3.8)

Un corte cerrado se confirma con la fecha del estado de cuenta, se corrige o vuelve a su estimado, y la app lista los movimientos que cambiaron de corte. Con el corte confirmado, una compra de sus últimos 3 días hábiles se puede pasar al siguiente y regresar. El dueño aprobó antes el contrato, la migración V10 y los textos.

**Decisiones del dueño.** Las devoluciones también se mueven, porque el banco puede cargarlas días después. Mover no cuenta entre las 5 ediciones del día ni va al historial: la app ya dice "Movida a mano".

**Sin dependencias nuevas.** El cálculo existía desde la 3.1. El cambio empieza en `transactions`, que pide a `cards` guardar el corte: así los dos módulos escriben en una sola transacción y ninguno depende del otro en círculo.

**Para probarlo sin esperar un mes**, `scripts/try-cutoffs.sh` agrega al demo de la base local una cuenta inventada con cortes ya cerrados.

**Reglas rotas a propósito.** Diez en el backend y ocho en la app. Las pruebas detectaron todas.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `security` | Al quitar cortes confirmados meses después, una compra movida podía quedar dos cortes adelante sin que la respuesta la mencionara | Aparece entre las movidas a mano, con su prueba |
| `qa` | Si se perdía la respuesta y la persona elegía otro día, la app negaba un cambio que sí se guardó | Dice que el intento anterior se guardó |
| `qa`, `designer` | Tras un cambio de otro teléfono, el calendario conservaba el día elegido, y otro toque lo pisaba | Muestra la fecha actual |
| `qa`, `designer` | Cualquier error al mover culpaba a otro dispositivo | Cada caso tiene su texto |
| `designer` | "Pasar al siguiente corte" aparecía sin decir cuándo conviene, y la lista no decía desde qué corte cambió cada compra | Corregido |
| `security` | Un token robado puede cambiar cortes sin dejar rastro, y el modelo de amenazas no lo decía | Riesgo documentado |

**Descartado.** Confirmar antes de "Volver a la fecha estimada": se deshace guardando otra vez la fecha del estado de cuenta.

### Completar Inicio (tarea 3.9)

Inicio muestra el límite, los días para el corte, los pagos pendientes, el gasto por tarjeta y categoría, los últimos movimientos y los que podrían pasar al siguiente corte. Todo llega de una ruta nueva de solo lectura. El dueño aprobó antes el contrato y los textos.

**Decisiones del dueño.** El aviso de pago se oculta hasta cerrar la app, sin guardarlo: dura 4 días como máximo.

**Sin dependencias, tablas ni migraciones nuevas.** El servidor calcula, porque en la app los montos son texto. La fila de un movimiento es la misma de Movimientos, y ahí se corrigió su altura con letra grande.

**Para probarlo cualquier día**, `scripts/try-home.sh` agrega al demo de la base local tres cuentas inventadas, una por cada grupo de avisos.

**Reglas rotas a propósito.** Nueve en el backend y catorce en la app. Tres no se detectaban y ya tienen su prueba: el primer día de "cerca del corte", la respuesta tardía de otra cuenta y pedir de nuevo los datos más de una vez. Una más no puede ocurrir: nada del corte abierto puede estar movido a otro.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa`, `product` | Si algo cambiaba entre las dos respuestas, la app decía que el gasto estaba actualizado sin estarlo | Vuelve a pedir las dos una vez. Si siguen distintas, lo dice |
| `qa`, `security` | Después de cambiar el límite, un resumen anterior podía seguir avisando con el viejo | Compara también el límite y la fecha de pago |
| `product` | El pago de un corte parcial no decía que lo era | Corregido |
| `product`, `designer` | La lista cerca del corte podía empujar todo lo demás | Muestra 3 y "Ver más" |
| `product` | "Tu corte va en ceros" aparecía aunque hubiera una compra y su devolución | Solo sin movimientos |
| `designer` | "Reintentar" desaparecía sin que VoiceOver dijera nada | Anuncia que actualiza y que terminó |
| `security` | La prueba de aislamiento no cubría la lista cerca del corte casi ningún día, y el modelo de amenazas prometía de más | Prueba con fecha fija, y texto corregido con su riesgo restante |
| `qa` | El script no mostraba el aviso de pago los jueves | Usa el siguiente día hábil |

**Descartado.** Subir el pago urgente por encima de los avisos: el orden es el que aprobó el dueño, y la pantalla saltaría al ocultarlo. Escribir el porcentaje junto a cada barra de categoría: el mockup no lo lleva, y la del límite se distingue por su texto. Mostrar la categoría en Inicio: el icono y VoiceOver la dicen, y el mockup tampoco la lleva. Avisar de otras cuentas en Inicio queda como idea.

### Llenar el demo (tarea 3.10)

El demo abre con dos cuentas inventadas y 26 movimientos, con fechas calculadas según el día. Una va al 78 % de su límite, para que la primera compra provoque el aviso; la otra tiene un pago próximo. El dueño aprobó antes el enfoque, el error nuevo y los dos textos.

**Cómo se reparte.** `auth` define qué necesita un demo y no sabe con qué se llena. `demo` tiene los datos, y `cards` y `transactions` escriben cada uno lo suyo. Todo ocurre en la transacción que crea al usuario. Sin rutas, tablas, migraciones ni dependencias nuevas.

**Los días difíciles.** Una prueba crea el demo en cada día de 2026 y 2027, porque los fines de semana, los festivos y los meses cortos mueven los cortes. El pago vence siempre el siguiente día hábil, así que el plazo de esa cuenta varía con el día.

**Tiempo.** Con 0.1 CPU, como en Render, y la base en la misma máquina, entrar pasó de 1.4 a 2.1 s la primera vez, y de 0.4 a 0.9 s la tercera.

**Reglas rotas a propósito.** Nueve. Ocho hicieron fallar una prueba. Ignorar el fallo de los datos no cambia nada: la transacción se deshace de todos modos.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama. `qa`, `security` y `product` aprobaron, sin hallazgos graves.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa` | Ninguna prueba repetía una petición con el demo lleno | Agregada: responde con la compra ya guardada |
| `security` | El modelo de amenazas no mencionaba la inserción por lotes | Corregido |
| `product` | La suscripción se cobraba dos veces en 21 días | Se repite cerca de un mes después |

### Sentry en el backend y versión 4 del aviso (tarea 3.11, primer PR)

El backend avisa por correo de los errores inesperados, sin mensajes ni datos de nadie ([ADR 0015](adr/0015-monitoreo-de-errores.md)). La versión 4 del aviso nombra a Sentry, dice que Gemini solo recibe el comercio y explica las 24 horas del demo. El dueño aprobó antes el texto, la región y el envío directo desde la app, que llega en otro PR.

**Una dependencia nueva,** la librería base de Sentry. Sin rutas, tablas ni cambios en el contrato.

**Un riesgo anterior que se cerró.** RP-02 aceptaba que el mensaje de un error en un listener llegara al log, porque lo escribe Spring Modulith. Ahora el log solo dice qué listener falló y el tipo del error.

**Memoria.** Con el límite de 512 MB: 199 MB antes, 187 MB con Sentry apagado y 191 MB encendido. La diferencia es menor que la variación entre arranques.

**Reglas rotas a propósito.** Nueve, y todas se detectaron.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa`, `security` | Si la base falla al guardar un login, la persona vuelve a la app con un error y nadie recibe aviso | Se reporta, con su prueba |
| `qa` | La utilidad de Spring que reconoce un teléfono desconectado también acepta una conexión perdida con la base, y no termina si un error se causa a sí mismo | Reemplazada por una comprobación propia. Las dos sospechas se confirmaron |
| `qa` | Ninguna prueba mandaba un cuerpo en la petición que falla | Agregada |
| `security` | El límite por hora no cubre a quien tenga el DSN, y algunos 500 los responde Spring | Riesgos documentados |
| `product` | La guía no decía cómo preparar el proyecto en Sentry ni que un error repetido puede no mandar otro correo | Corregida |

### Build de la imagen más rápido (tarea 3.11, segundo PR)

Cada release cambia la versión en `pom.xml`, y eso volvía a descargar todas las dependencias. Ahora viven en una caché de BuildKit, fuera de las capas de la imagen.

**Tiempo.** En la computadora del dueño, un build que solo cambia la versión pasó de 203 a 93 s: la descarga bajó de unos 125 a 13 s. Con la caché vacía no hay mejora. En CI tampoco, porque cada corrida empieza en una máquina limpia. Falta comprobar si Render conserva esta caché entre despliegues.

**Reglas rotas a propósito.** Dos: quitar la caché de un paso y usar otra distinta en el siguiente. Las dos hicieron fallar la prueba nueva.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `security` | La caché también guardaba Maven, y el wrapper solo comprueba su SHA-256 al descargarlo: uno alterado se usaría siempre | Maven quedó en una capa; la caché solo guarda las dependencias |
| `security` | La guía decía cómo conservar la caché, no cómo borrarla tras un compromiso | Agregado, también en el modelo de amenazas |
| `qa` | Si se borra la caché pero no la capa anterior, `package` descarga todo sin reintentos | Ese paso también reintenta |

### CI por áreas (tarea 3.11, tercer PR)

Un PR solo corre los checks que puede romper: un cambio de documentos ya no prueba el backend ni la app. Un release tampoco los corre, pero solo si el contenido prueba que nada cambió además de la versión y el historial. En `main` corre todo, porque de ahí despliega Render.

**Si hay duda, corre todo.** Un job se omite solo con un `false` claro. Un error, una respuesta vacía o un cambio en las propias reglas los corre todos.

**Reglas rotas a propósito.** Nueve, y todas hicieron fallar una prueba.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `security` | Un PR hacia otra rama podía omitir sus checks y luego cambiar su base a `main`, donde seguirían contando | Las omisiones solo valen en los PR hacia `main` |
| `security` | Un falso release podía cambiar `false` por `0` en la configuración de la app, porque Python los toma como iguales | Se comparan como texto |
| `qa` | Ninguna prueba fijaba que decide el script de `main` | Agregada |
| `qa` | Un error del script dejaba su job en verde | Ahora se ve en rojo, y todo corre igual |

### Sentry en la app (tarea 3.11, cuarto PR)

La app avisa de sus errores inesperados con la misma lista cerrada que el backend. No envía nada antes de que la persona acepte la versión 4 del aviso, ni en el demo.

**Una dependencia nueva,** `@sentry/react-native`, en la versión que fija Expo. La app pasa de 3.2 a 5.2 MB. Se propuso hacerlo con código propio, sin ese peso, y el dueño eligió la librería oficial.

**Reglas rotas a propósito.** Veintiuna. Una no se detectó al principio y se reforzó su prueba; ahora se detectan todas.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa`, `security` | Si la librería fallaba por dentro, enviaba ese fallo sin pasar por el filtro, con el mensaje y aun en el demo | Confirmado con una prueba. La corrección que sugirieron no bastaba; ahora se revisa todo justo antes de salir y solo pasa lo que el filtro aprobó |
| `qa` | Un error que es su propia causa congelaba la app en desarrollo | Corregido |
| `qa` | Un error del demo podía salir si alguien entraba con su cuenta un instante después | El permiso se revisa al ocurrir y al enviar |
| `qa` | Sin red, el error se pierde y el mismo espera una hora | Aceptado y documentado |
| `security` | Un mensaje de varias líneas podía pasar por nombre de función | Se descarta lo que no nombre un archivo del código |
| `product` | La guía no bastaba para probarlo por primera vez | Pasos completos |

### Cierre de la fase (tarea 3.12)

Este PR solo cambia documentos. El contrato, la base y las dependencias quedan igual.

**Índices.** Los actuales bastan ([ADR 0016](adr/0016-indices-de-cards-y-transactions.md)). El más útil acelera buscar las devoluciones de cada movimiento borrado: 14 ms contra 107 al borrar 328. La medición mostró también que sumar un corte no aprovecha la fecha del índice; se acepta y se revisa en la Fase 4.

**Arranque en frío.** En Render, tras 18 minutos sin uso, con el mismo método que en la Fase 2:

| Despertar | Arranque de Spring, según el log | Respuesta con el servidor dormido |
|---|---|---|
| 1 | 29.2 s | 42.2 s |
| 2 | 29.9 s | Descartada: otra petición lo despertó antes |
| 3 | 28.8 s | 38.3 s |

En la Fase 2 fueron de 26.7 a 30.8 s de Spring y de 37.2 a 57.4 s de respuesta. La espera normal sigue cerca de 40 s.

**Memoria.** En local, con 0.1 CPU, 512 MB, sin swap y el login configurado con valores inventados:

| Momento | Fase 2 | Fase 3 |
|---|---|---|
| Al arrancar | 168 MB | 194 MB |
| Tras tres demos con doce renovaciones | 172 MB | 199 MB |
| Tras 200 peticiones, 20 a la vez | 177 MB | 211 MB |
| Máximo | 180 MB | 219 MB, un 43 % del límite |

Las peticiones de esta fase leen cuentas, resúmenes y movimientos de demos llenos, así que trabajan más que las de la anterior. Sentry estaba apagado; en la 3.11, encenderlo cambió menos que la variación entre arranques.

**Alertas de Dependabot.** Son las mismas tres. Las últimas versiones de Expo y Jest, y la de Sentry que fija Expo, todavía piden las afectadas ([RP-04](threat-model.md#rp-04-dependencias-acciones-o-imágenes-comprometidas)).

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa`, `security` | `SECURITY.md` prometía un máximo estricto de movimientos y ediciones al día, y borrar devuelve el lugar | Lo dice |
| `qa` | El ADR omitía consultas que leen todos los movimientos de una persona, y un índice repetido de `credit_accounts` | Medidas y agregado |
| `qa` | Una sola prueba no bastaba para afirmar que ninguna respuesta lleva campos sin documentar | Cita también las que revisan las listas con datos |

**Un fallo sin causa confirmada.** Justo después de la suite del backend, un archivo de pruebas de la app falló con 21 casos, en una corrida de 124 s. Repetida sola pasó completa. Se sospecha de la lentitud de la computadora, pero no se guardó el detalle del error.

**Lo que encontró el dueño en el iPhone.** Al entrar con Google o con el demo, Inicio se quedaba cargando hasta cambiar de pestaña, y ya había pasado antes. La app nunca pedía las cuentas: el router monta Inicio antes de darlo por visible, y el aviso que espera `useFocusEffect` no llega. Se reemplazó por un hook propio en otro PR ([#141](https://github.com/ahernandez986/control-de-gastos/pull/141)), con siete pruebas y una regla de lint.

**Lección.** Las pruebas de entrada solo buscaban el título de Inicio, así que pasaban con la pantalla cargando. Ahora entran, no tocan nada más y esperan el gasto.

## Fase 4: meses sin intereses

El dueño aprobó tres tareas: cálculo y API (4.1), detalle y Movimientos (4.2), Inicio y cierre (4.3). La devolución total pasó de la 4.3 a la 4.1, para que ningún total quede mal entre una tarea y otra.

### Cálculo y API (tarea 4.1)

**Solo se guarda el plazo.** La base no conoce los periodos, así que deja fuera de sus sumas las compras a meses y sus devoluciones, y `PlannedPurchase` las agrega en Java. La lista, el resumen y las cuentas usan ese mismo cálculo.

**La devolución que completa el monto** cancela las mensualidades desde su periodo y resta solo la diferencia. Con una sola devolución, eso es acreditar las que ya pasaron. Con varias, puede sumar en lugar de restar, si las anteriores ya habían devuelto más de lo cobrado.

**`cards` entrega un calendario** con cada cuenta que lee, para saber el periodo de una fecha sin otra consulta. El módulo `installments` es Java puro y no depende de nadie.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa` | La devolución que completa el monto se elegía por fecha. Si se movía otra a mano, la compra terminaba en cero, pero cada corte quedaba mal | Se eligen por su corte, con su prueba |
| `qa` | Faltaban pruebas de paginación, cambio de cuenta, devoluciones en varios cortes y a otra tarjeta | Agregadas |
| `security` | Las pruebas de aislamiento no protegían la consulta nueva, porque la compra de la víctima no tenía meses | Ahora los tiene, y quitar el filtro por usuario las hace fallar |
| `security` | Cada página repetía todas las mensualidades de compras anteriores | Solo van en la primera |

**Lección.** Comparar las tres pantallas entre sí no basta: usan el mismo cálculo, así que coinciden también cuando está mal. Las pruebas comparan además con montos escritos a mano.

### Detalle y Movimientos (tarea 4.2)

Solo cambió la app. El dueño decidió que las mensualidades de compras anteriores van arriba de los días, y que una compra de pago único ya devuelta completa no ofrece meses.

**Nada se guarda al tocar el interruptor.** La vista previa usa los plazos que ya trae el detalle, y los meses tienen su propio botón.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa` | Si se perdía la respuesta y la persona deshacía su elección, desaparecía el aviso, aunque el servidor quizá ya tenía los meses | El aviso y los botones se quedan hasta saber qué guardó el servidor |
| `qa` y `security` | Tras un rechazo que no era un conflicto, el siguiente intento podía pisar el cambio de otro teléfono | La elección recuerda la versión que vio la persona. Si cambió, se descarta y se avisa |
| `security` | Al recargar, la tarjeta podía desaparecer con un cambio pendiente y ocultar las demás acciones | El cambio se descarta con ella |
| `security` | Una lectura vieja podía reemplazar lo recién guardado, también al editar o mover | Se ignora lo que se leyó antes de guardar |
| `designer` | Una compra cancelada seguía destacando el monto por corte, y una devolución que suma parecía un abono | Se destaca la cancelación, y la fila lo dice con palabras |
| `designer` | El interruptor mide menos de 44 pt | Toda la fila lo cambia |

**Lección.** Una respuesta perdida no termina cuando la persona cambia de idea: mientras no se lea de nuevo, la app no sabe qué hay guardado.

### Inicio y cierre de la fase (tarea 4.3)

Inicio muestra lo que se cobra a meses en este corte, lo pendiente y cuántas compras siguen activas. La API ya enviaba esos datos desde la 4.1, así que no cambiaron el contrato, la base ni las dependencias.

**El demo tiene una compra a 6 meses en el corte anterior.** Por eso muestra también las mensualidades de compras anteriores, y su gasto sigue en el 78 % del límite. La prueba que crea el demo en cada día de 2026 y 2027 revisa que la compra nunca caiga en el corte abierto.

**Consultas.** No falta ningún índice ([ADR 0016](adr/0016-indices-de-cards-y-transactions.md)). Leer las compras a meses de una cuenta tarda unos 3 ms, con 158 o con 3,008.

**Memoria.** En local, con el mismo método que en la Fase 3:

| Momento | Fase 3 | Fase 4 |
|---|---|---|
| Al arrancar | 194 MB | 171 MB |
| Tras tres demos con doce renovaciones | 199 MB | 175 MB |
| Tras 200 peticiones, 20 a la vez | 211 MB | 186 MB |
| Máximo | 219 MB | 190 MB, un 37 % del límite |

No se observó un aumento, ni con 2,001 compras a meses en una cuenta (188 MB). La fase tampoco hizo nada para bajarla: la diferencia puede ser variación entre arranques.

**Arranque en frío.** En Render, tras 18 minutos sin uso, con la versión de la 4.1:

| Despertar | Arranque de Spring, según el log | Respuesta con el servidor dormido |
|---|---|---|
| 1 | 30.2 s | 42.3 s |
| 2 | 30.4 s | 43.2 s |
| 3 | 29.1 s | 42.3 s |

En la Fase 3 fueron de 28.8 a 29.9 s de Spring y de 38.3 a 42.2 s de respuesta. La espera normal sigue cerca de 40 s.

**Alertas de Dependabot.** Son las mismas tres, y el dueño las acepta hasta cerrar la Fase 5. En Sentry no hay errores nuevos: solo está el de prueba de la 3.11.

**Reglas rotas a propósito.** Siete, cinco en la app y dos en el demo. Todas hicieron fallar una prueba.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `designer` | Con letra algo más grande, un monto de seis cifras se partía a media cifra | Ahora baja completo debajo del otro. Falta verlo en el iPhone |
| `qa` | La prueba diaria del demo no sumaba la mensualidad, así que el 78 % solo se comprobaba en un día | Usa el cálculo de la app en cada día de los dos años |
| `qa` | Inicio pide las cuentas y después el resumen: el tiempo al abrir la app es la suma, no el mayor | Corregido en el modelo de amenazas y en el ADR |
| `qa` | Ninguna prueba cubría la tarjeta con letra grande, y una conclusión sobre la memoria iba más allá de los datos | Agregada y corregida |
| `security` | El modelo de amenazas no decía que las rutas de los meses ya tienen su ataque y sus consultas revisadas | Agregado |

## Fase 5: captura automática

### Token de captura (tarea 5.1)

La app crea, muestra una vez y revoca el token que usará Atajos, en la pantalla "Conectar Atajos". Agrega la tabla `ingestion_tokens`, tres rutas y la dependencia `expo-clipboard`, que permite copiar el token solo en ese teléfono y por 10 minutos. La ruta que recibe notificaciones llega en la 5.2.

**La confirmación con Google se comparte.** Borrar la cuenta y crear el token usan el mismo código y las mismas pantallas.

**Reglas rotas a propósito.** Dieciséis: diez en el servidor y seis en la app. Todas hicieron fallar una prueba.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama. Ninguna halló algo que bloqueara.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `security` | RA-01 también permite obtener un token de captura, que no vence y sobrevive a las sesiones | Agregado a RA-01. El dueño lo confirma al revisar el PR |
| `security` | El token quedaba en la imagen que iOS guarda al cambiar de app | La app lo oculta al salir. Falta verlo en el iPhone |
| `security` y `qa` | Apagar el login no detiene los tokens de captura | Documentado: para detenerlos, quitar los correos de la lista |
| `qa` | El último uso no cambiaba al volver de Atajos | Se actualiza al regresar, y una respuesta vieja ya no puede mostrar un token revocado |
| `qa` | Faltaban pruebas del anuncio de VoiceOver y de la captura con un aviso nuevo sin aceptar | Agregadas |
| `designer` | "Listo" descartaba el token aunque no se hubiera copiado | Ahora pregunta antes de salir |
| `designer` | Al reintentar se borraba el aviso de que el token pudo crearse | El aviso se conserva |
| `designer` | "Aún no tienes un token" suena raro después de revocar | Sin cambio: el dueño aprobó ese texto y él decide |
| `qa` | El aviso de privacidad no nombra el token | Sin cambio: ya habla de los dispositivos y la actividad de seguridad. El dueño decide si se agrega en la próxima versión |

### Recibir notificaciones y leer compras de Banamex (tarea 5.2)

La ruta `POST /api/v1/ingestions` recibe el mensaje con el token de captura, lo guarda, lo interpreta y registra la compra. Agrega la tabla `ingestion_events` y ninguna dependencia. Las decisiones están en el [ADR 0018](adr/0018-recepcion-de-notificaciones.md).

**Decisiones del dueño**, al aprobar la propuesta: mandar solo el origen y el mensaje, borrar en el momento los depósitos y cargos a cuenta de cheques, y los límites de la captura.

**Reglas rotas a propósito.** Veinticinco en el servidor. Veinticuatro hicieron fallar una prueba. La otra juntaba espacios antes de leer el texto; ninguna prueba la necesitaba porque no hacía falta, y se quitó.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama. Ninguna halló algo que bloqueara.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa` y `security` | Un comercio que parece un número de tarjeta duraba más de 30 días si la compra quedaba pendiente por otro motivo | Nunca se guarda fuera del texto, sea cual sea el motivo |
| `qa` y `security` | Una copia sin leer seguía pendiente aunque la compra ya estuviera registrada | El reenvío la borra |
| `qa` y `security` | El reenvío de un texto desconocido creaba otro pendiente | Si es idéntico y trae fecha y hora, se guarda una vez |
| `qa` | Un monto con miles y sin centavos ni moneda se ignoraba | Ahora cuenta como monto |

### Por revisar (tarea 5.3)

La pantalla "Por revisar" muestra lo que no se pudo registrar solo, para completarlo o descartarlo, e Inicio avisa cuántas compras esperan. Agrega dos rutas y el estado "descartada", sin tablas ni dependencias nuevas. Las decisiones están en el [ADR 0018](adr/0018-recepcion-de-notificaciones.md).

**Decisiones del dueño**, al aprobar la propuesta: el aviso de Inicio va debajo del gasto, y el mensaje del banco se muestra si falta el monto o el comercio.

**Reglas rotas a propósito.** Diecinueve: once en el servidor y ocho en la app. Todas hicieron fallar una prueba.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama. Ninguna halló algo que bloqueara.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa` | Después de descartar una y completar otra, seguía el mensaje de la primera | El mensaje se quita al salir de la lista |
| `qa` | Si la lista no se actualizaba, se perdía la confirmación de lo guardado, y en Inicio, el conteo conocido | Se muestran las dos cosas |
| `qa` | Faltaban pruebas de letra grande, de completar y descartar a la vez, de una tarjeta desactivada y de una fecha anterior a la cuenta | Agregadas |
| `security` | El modelo de amenazas no decía que un token de acceso robado permite descartar sin deshacer, ni leer un código de seguridad con monto | Agregado como riesgo restante |
| `designer` | Sin tarjeta elegida, la fecha reconocida no aparecía marcada y un toque la perdía | Se ofrecen los días que acepte alguna cuenta |
| `designer` | El formulario no mostraba la terminación, que hace falta para elegir la tarjeta | Muestra el banco y la terminación |
| `designer` | Con letra grande, el aviso de Inicio le quitaba espacio a "Agregar mi tarjeta", y los botones podían partirse | El aviso se desplaza con el contenido y los botones se apilan |
| `designer` | "Reintentar" no daba respuesta, y una falla de red mostraba dos errores en Inicio | El botón dice qué hace, VoiceOver anuncia el resultado y queda un solo error |

### Banorte y cancelaciones de Banamex (tarea 5.4)

La captura lee las compras de Banorte y quita el nombre de la persona antes de guardar. Una cancelación de Banamex cancela su compra, que sale de todos los totales y sigue visible. Agrega la migración V15 y ninguna ruta ni dependencia.

**Decisiones del dueño**, al aprobar la propuesta: el token de captura puede cancelar una compra, como única excepción a "no puede leer ni editar nada"; una compra cancelada solo se puede ver o borrar; y los textos de los motivos nuevos.

**Reglas rotas a propósito.** Veintinueve: veintiuna en el servidor y ocho en la app. Solo una pasó sin que fallara una prueba: buscar la compra sin filtrar por usuario, porque las tarjetas ya son de la persona. Se agregó su prueba.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `security` y `qa` | Los 30 días se contaban desde la fecha del texto, así que una fecha falsa alcanzaba cortes viejos | La cancelación debe ser de los últimos 7 días; si no, queda por revisar |
| `security` y `qa` | El nombre quedaba guardado con otros saltos de línea, con "¡Hola!" o con "de la" | El saludo cubre esos casos. Una prueba existente detectó que la primera corrección agotaba la pila con un texto largo |
| `qa` | La app podía decir que una compra cancelada "ahora cuenta en el corte" | Revisa primero si está cancelada |
| `qa` | Una compra renombrada puede no encontrarse el día 30 | Documentado en el [ADR 0018](adr/0018-recepcion-de-notificaciones.md): queda por revisar |
| `designer` | La app decía "otro dispositivo" cuando la canceló el banco | Lo dice con sus palabras |
| `designer` | "Guardar devolución" quedaba apagado sin explicación | El motivo se queda en pantalla |
| `designer` | Con una terminación de Banorte sin registrar, se pedía agregar una tarjeta | Pide revisar la terminación de la cuenta |
| `designer` | "No tienes compras por revisar" no menciona las cancelaciones | Sin cambio: también es cierto, y es un texto aprobado |

### Categorías por comercio (tarea 5.5)

Una compra que llega sola toma la última categoría que la persona eligió para ese comercio. Agrega la migración V16, con un índice medido en el [ADR 0016](adr/0016-indices-de-cards-y-transactions.md), y ninguna ruta, pantalla ni dependencia.

**Decisiones del dueño**, al aprobar la propuesta: quitar la categoría también es elegir, y heredarla no.

**Reglas rotas a propósito.** Catorce, en el servidor. Solo una pasó sin que fallara una prueba: ordenar por cuándo se registró la compra y no por cuándo se eligió la categoría. La prueba registraba las dos compras en el mismo instante; se corrigió.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama. Ninguna halló algo que bloqueara.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa` | Una compra capturada antes de V16 pierde el nombre del banco si se renombra | Sin cambio: producción no tenía movimientos. La migración lo dice |
| `qa` | La especificación no decía qué pasa al completar un pendiente sin elegir categoría | Agregado: decide la persona, y queda sin ella |
| `qa` | Faltaban pruebas de un pendiente sin nombre del banco, de mover y cancelar de verdad, y de heredar tras cambiar la elección | Agregadas |
| `security` | El nombre que escribió el banco ahora dura lo mismo que la compra, aunque la persona la renombre | Agregado al modelo de amenazas como riesgo restante. El dueño decide si lo aclara la próxima versión del aviso |

### Guía de Atajos y cierre de la fase (tarea 5.6)

La pantalla "Cómo conectar Atajos" y [`shortcut-setup.md`](shortcut-setup.md) explican cada paso. La prueba de conexión manda un texto sin monto: el servidor responde `IGNORED`, no guarda nada y actualiza "Último uso". No cambiaron el contrato, la base ni el código del servidor.

**Decisiones del dueño**, al aprobar la propuesta: comparar durante 3 días lo que llega con los movimientos del banco antes de fusionar, aceptar tres alertas medias de Dependabot hasta cerrar la Fase 7, y dejar para la Fase 6 la versión del aviso que nombre el token y el comercio tal como lo escribe el banco.

**Memoria.** En local, con el mismo método que en la Fase 4:

| Momento | Fase 4 | Fase 5 |
|---|---|---|
| Al arrancar | 171 MB | 172 MB |
| Tras tres demos con doce renovaciones | 175 MB | 180 MB |
| Tras 200 peticiones, 20 a la vez | 186 MB | 189 MB |
| Tras 30 notificaciones, 5 a la vez | No aplica | 190 MB |
| Máximo | 190 MB | 194 MB, un 38 % del límite |

La diferencia es menor que la variación entre arranques. Las 30 notificaciones quedaron por revisar, porque esa persona no tenía tarjetas.

**Alertas de Dependabot.** Había doce. Nueve se corrigen: ocho de `node-forge` y una de `minimatch`. Las otras tres siguen aceptadas ([RP-04](threat-model.md#rp-04-dependencias-acciones-o-imágenes-comprometidas)). En Sentry no hay errores nuevos.

**Reglas rotas a propósito.** Ocho, en la app. Todas hicieron fallar una prueba.

**Lo que encontraron las revisiones**, hechas antes de publicar la rama. Ninguna halló algo grave.

| Quién | Hallazgo | Resultado |
|---|---|---|
| `qa` y `designer` | Para el segundo banco, la pantalla no decía que se cambiaran `source` y la app, y repetir los pasos invalidaba el primer token | Lo explica al final del paso 5 |
| `qa` | Sin la tarjeta registrada, la prueba funciona y cada compra queda por revisar | La guía lo pide antes de empezar |
| `qa` | Ninguna prueba comprobaba los valores que hay que escribir | Agregada |
| `designer` | No se distinguía el texto literal de la explicación, ni qué hacer si la prueba falla | Separados, con una frase para el error y otra para la espera |
| `security` | La guía decía que el token solo registra compras, pero también puede cancelar una conocida | Corregido en el documento |
| `security` y `qa` | El consejo para demasiados envíos no cubría el máximo del día | Agregado |
