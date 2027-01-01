# Guía visual

Cómo se ve Control de Gastos y qué reglas sigue cada pantalla. Los valores viven en [`mobile/src/theme/`](../../mobile/src/theme/tokens.ts): las pantallas los importan y nunca escriben un color o un tamaño a mano. Si falta un valor, se agrega al tema.

Los mockups miden 390 pt de ancho y están al doble de tamaño. **Todos los nombres, montos, fechas y terminaciones son inventados.**

## Pantallas

| Archivo | Origen |
|---|---|
| `Bienvenida`, `Inicio`, `Movimientos`, `Detalle y MSI`, `Por revisar`, `Tarjetas`, `Nueva cuenta`, `Seguridad` | Mockups del dueño |
| `Ajustes` | Propuesta de la tarea 2.2, solo con lo que existe en la Fase 2. Desde la tarea 3.6 la barra lleva Inicio, Movimientos, "+", Tarjetas y Ajustes, como en `Inicio`. "+" es un botón, no una pestaña |
| `Aviso de privacidad`, `Aviso actualizado` | Propuesta. El texto es de muestra; el definitivo está en [`aviso-de-privacidad.md`](../aviso-de-privacidad.md). "Borrar mi cuenta" abre `Borrar cuenta`, con la misma reautenticación |
| `Borrar cuenta`, `Confirmar borrado` | Propuesta. Entre una y otra, Google pide entrar de nuevo. El permiso vence 5 minutos después de ese login: si vence, la app lo anuncia y regresa a `Borrar cuenta` |
| `Carga`, `Vacio`, `Error` | Propuesta de los tres estados. `Vacio` muestra también la franja del modo demo |

### Diferencias con los mockups

Donde un mockup y esta lista no coinciden, vale la lista.

| Mockup | Qué cambia | Por qué |
|---|---|---|
| `Bienvenida` | La "G" del botón de Google va con sus colores oficiales sobre fondo blanco | Lo exigen las [reglas de marca de Google](https://developers.google.com/identity/branding-guidelines). También fijan su letra, Google Sans, y sus colores: los tokens `google…` solo se usan en ese botón |
| `Bienvenida` | El texto dice "Al continuar con Google aceptas el Aviso de privacidad", antes del botón | El demo no requiere aceptación. Debajo de su botón se explica qué guarda |
| `Aviso actualizado` | "Tus datos no se borran, salvo que tú lo pidas" solo se muestra a quien ya había aceptado una versión. Quien nunca aceptó ninguna ve otro título y se le dice que su cuenta se borrará desde las 24 horas de su primer ingreso | [ADR 0009](../adr/0009-purga-sin-sondeo.md) |
| `Aviso actualizado` | No lleva el resumen "Qué cambió", solo el enlace al texto completo | La API no tiene ese dato. El dueño lo dejó para cuando haya más usuarios; la versión 2 se publicó sin él |
| `Aviso actualizado` | "No acepto" abre una confirmación con cerrar sesión, borrar la cuenta o cancelar | Sin sesión ya no se puede borrar la cuenta |
| `Borrar cuenta` | Dice "Tus cuentas de crédito, tarjetas, compras y devoluciones", sin categorías | Las categorías son una lista fija, no datos de la persona |
| `Nueva cuenta` | Tiene un segundo paso, "¿Desde cuándo cuenta?", con las fechas estimadas. Ninguna opción viene marcada | El dueño decidió que cada persona elige el inicio |
| `Nueva cuenta` | Permite varias tarjetas desde el alta. Banorte pide aparte la terminación de la cuenta | Una física y una virtual comparten el corte; en Banorte la notificación muestra la cuenta |
| `Nueva cuenta` | El tipo de tarjeta se elige entre tres botones a la vista, no en una lista desplegable | Un toque menos, y VoiceOver lee las opciones sin abrir nada |
| `Tarjetas` | Todas las cuentas se ven igual, sin encabezado verde en la primera | Ninguna es la principal. El dueño lo confirmó al mostrar el gasto |
| `Tarjetas` | Muestra las fechas de corte y de pago además del gasto | Son lo que la persona compara con su estado de cuenta |
| `Inicio` | Muestra una cuenta a la vez. Con varias, se elige en una lista plegada y abre en la última usada | Cada cuenta tiene su propio corte: sumar cortes distintos no dice nada. |
| `Inicio` | La tarjeta de MSI dice también "Lo pendiente se cobra después de este corte", salvo que no quede nada pendiente. La tarjeta no aparece sin compras a meses activas. Una compra es activa si tiene una mensualidad en este corte o después | Sin esa frase, lo pendiente podría entenderse como una deuda de este corte. VoiceOver lee "meses sin intereses", no la abreviatura |
| `Inicio` | Los avisos del límite y del corte van debajo del gasto. El del pago va dentro de la tarjeta "Pago del corte anterior", que se queda hasta su fecha límite | Cada aviso queda junto al dato que lo explica |
| `Inicio` | El aviso de pago se oculta hasta cerrar la app | La app no sabe si ya se pagó, y el aviso dura 4 días como máximo: no vale la pena guardarlo |
| `Inicio` | Lista los movimientos que podrían pasar al siguiente corte, en los últimos 3 días hábiles | El banco los carga días después |
| `Inicio` | "Podrían pasar al siguiente corte" muestra 3 y "Ver más" | Hasta 10 filas alejarían lo demás |
| `Inicio` | Los últimos movimientos llevan el icono de su categoría, y todas las barras miden 8 pt | La fila es la misma de `Movimientos`, y una sola barra basta |
| `Inicio` | Dice "Últimos movimientos" y "Ver todos", con el día y sin la hora | También hay devoluciones, y la hora no se guarda |
| `Inicio` | Debajo del gasto dice "Es lo que has registrado hasta hoy; puede no coincidir con tu banco." | Es una suma de la app, no el saldo del banco |
| Nueva compra | No tiene mockup. Vienen puestos hoy y la última tarjeta; la tarjeta y la categoría son listas plegadas, y la fecha son "Hoy", "Ayer" y "Otra fecha" | Lo normal es escribir solo el monto y el comercio. Las listas pueden pasar de 10 opciones |
| Nueva compra | Arriba se elige "Compra" o "Devolución". La devolución de una compra se registra desde su detalle: trae el comercio y la tarjeta, y no pide categoría | La categoría es la de su compra |
| `Inicio`, `Tarjetas` | Un corte negativo dice "Saldo a favor del corte" y el monto va sin signo | Se entiende sin saber qué significa un gasto negativo |
| Nueva compra, `Nueva cuenta` | "Otra fecha" abre el calendario de iOS, siempre en claro y con `primary` | La app no tiene tema oscuro |
| `Movimientos` | Muestra una cuenta y un corte a la vez, con flechas para ver los anteriores. Los filtros por tarjeta y categoría son listas plegadas | Su total es el de Inicio. Las listas pasan de 10 opciones y se leen bien con letra grande |
| `Movimientos` | No lleva buscador, hora ni otro botón "+" | La búsqueda quedó fuera de la Fase 3, la hora no se guarda y "+" ya está en la barra. Las canceladas se ven como en el mockup |
| `Movimientos` | Una devolución dice "Devolución" en lugar de su categoría y lleva el signo "−". Si el corte queda negativo, dice "Saldo a favor: $250.00". Con un filtro conserva el signo: "−$200.00 de $300.00" | VoiceOver puede saltarse el signo, y el color no basta. Con un filtro se comparan dos montos |
| `Movimientos` | Con un filtro, el total dice "$634.00 de $8,450.20" | El total del corte sigue a la vista |
| `Movimientos` | El icono de cada compra mide 36 pt y la tarjeta conserva su margen de 20 pt | Son las medidas del resto de la app |
| `Movimientos` | Un corte cerrado lleva "Confirmar corte", o "Corregir corte" si ya está confirmado. Abre su propia pantalla, con el calendario a la vista, y al guardar lista qué movimientos cambiaron de corte | El corte se compara con el estado de cuenta. La lista explica por qué cambió un total |
| `Movimientos`, `Detalle y MSI` | Una compra movida dice "Movida a mano". Se mueve y se regresa desde su detalle, con un botón secundario y sin confirmar | Se puede deshacer con el mismo botón |
| `Detalle y MSI` | Primero muestra los datos y el historial; "Editar compra" abre el formulario de Nueva compra. El historial va debajo, no en otra pantalla | Un toque no debe cambiar nada por accidente |
| `Detalle y MSI` | "Registrar devolución" es un botón secundario. Las devoluciones de una compra van en su propia tarjeta, con lo que queda por devolver, y cada una abre su detalle | Se ve de dónde sale el total sin salir de la compra |
| `Detalle y MSI` | "Borrar compra" va en `danger` y pide confirmar. No muestra "Confirmada" ni el origen | Es definitivo. El origen no cambia lo que la persona puede hacer con la compra |
| `Tarjetas` | Tocar una tarjeta abre su edición. "Agregar tarjeta a esta cuenta" es un botón secundario, sin borde punteado | Un solo estilo de botón. La flecha indica que la fila se abre |
| `Tarjetas` | Las cuentas archivadas van al final, en su propia sección, y una tarjeta desactivada lo dice con texto | No deben confundirse con las que se usan |
| `Nueva cuenta` | Editar una cuenta usa los mismos campos, sin banco ni fecha de inicio, y muestra "Tus fechas nuevas" antes de guardar otro corte | El dueño decidió que esos dos datos quedan fijos |
| `Vacio` | La franja dice que la cuenta de prueba "deja de funcionar a las 24 horas", no que se borra | Se borra después, en la siguiente limpieza ([ADR 0009](../adr/0009-purga-sin-sondeo.md)) |
| `Seguridad` | Cerrar otras sesiones pide primero confirmar y después el código del iPhone. Sin código, basta confirmar. Cancelar no muestra nada; una interrupción o un fallo se explican en la franja, que queda fija arriba | Quien tome el teléfono desbloqueado no debe poder hacerlo |
| `Seguridad` | La actividad muestra 10 eventos y "Ver más actividad" | Pueden ser hasta 100, y "Borrar mi cuenta" va al final |
| `Seguridad` | Lo de ayer lleva también la hora: "Ayer 23:59" | Ayuda a reconocer si fuiste tú |
| `Detalle y MSI` | "Registrar devolución" va en `primary`, no en rojo | No es una alerta ni destruye datos |
| `Nueva cuenta`, `Movimientos` | El borde de los campos y del buscador usa `inputBorder`, más oscuro | El de los campos tiene un contraste de 1.36:1 y el del buscador es más claro; se necesita 3:1 |
| `Seguridad` | "Cerrar las demás sesiones" va en `danger`, como "Cerrar" | Es la misma acción destructiva |
| `Tarjetas` | Lo relacionado con Atajos no se muestra | Tiene su propia pantalla, "Conectar Atajos" |
| `Seguridad` | "Conexión con Atajos" no va aquí: tiene su propia pantalla, "Conectar Atajos", que se abre desde `Ajustes`. Aquí quedan sus eventos | Un solo lugar para el token y la guía |
| `Seguridad` | En "Conectar Atajos", "Revocar" es un botón del ancho de la tarjeta y pide confirmar. "Crear token nuevo" va fuera de ella, y el dispositivo no lleva recuadro gris | Con letra grande no cabe junto al dispositivo, y las compras dejan de llegar |
| Cómo conectar Atajos | No tiene mockup. Se abre desde "Conectar Atajos" con un botón secundario. Una tarjeta por paso, la dirección del servidor con su botón para copiarla, y los avisos al final | La persona va y viene entre esta pantalla y Atajos, así que cada paso se encuentra por su número |
| `Detalle y MSI` | No lleva el plazo "Otro" ni el botón para elegir la primera mensualidad | Los seis plazos cubren lo habitual, y la primera mensualidad sigue el periodo de la compra. Vale para la Fase 4 |
| `Detalle y MSI` | Los meses se guardan con su propio botón, "Guardar meses" o "Volver a pago único", dentro de su tarjeta. Al encender el interruptor ningún plazo viene marcado. Mientras haya un cambio sin guardar, las demás acciones no se muestran | Un toque no debe cambiar nada por accidente, y otra acción perdería lo elegido |
| `Detalle y MSI` | Los plazos van en dos filas de tres. La vista previa dice las fechas del primer y del último corte, no solo el mes, y cuánto es la última mensualidad si cambia | Sin "Otro" quedan seis. La persona compara cortes, y un corte puede caer en el mes siguiente |
| `Detalle y MSI` | Una compra de pago único ya devuelta completa no ofrece meses. Si ya los tenía, destaca cuántas mensualidades se cancelaron, en lugar del monto por corte | No queda nada que repartir. Por eso, al quitarle los meses se avisa que no podrá volver a ponerlos |
| `Movimientos` | "Mensualidades de compras anteriores" va antes de los días, con 3 filas y "Ver más". El resumen dice "5 movimientos y 2 mensualidades anteriores" | Al final quedaría escondida, y no se entendería el total |
| `Movimientos` | Una devolución que cancela mensualidades muestra lo que resta en su corte y, debajo, "de $12,000.00". Si no resta, lo dice con palabras: "Suma en su corte" o "No cambia el total" | Es lo que cuenta en el total de la lista. El color no basta |
| `Por revisar` | Un solo diseño para todos los casos: el motivo y dos botones, "Completar" y "Descartar". No existe "Posible duplicado" | Una sola forma de resolver cualquier caso |
| `Por revisar` | "Agregar tarjeta" no existe: la explicación dice que se agregue en `Tarjetas` y después se complete | Agregar una tarjeta no registra sola la compra, y dos botones distintos según el caso confunden |
| `Por revisar` | Si falta el monto o el comercio, muestra el mensaje del banco, también en el formulario | Sin él, habría que buscar la compra en la app del banco |
| `Por revisar` | "Completar" abre el formulario de Nueva compra con lo que se reconoció. La tarjeta solo viene elegida si su terminación corresponde a una sola | Poner la última usada registraría la compra en la tarjeta equivocada |
| `Inicio` | "Por revisar" va debajo del gasto, con cualquier cuenta y también sin cuentas | Explica por qué puede faltar gasto, y lo pendiente todavía no es de ninguna cuenta |
| `Inicio` | El aviso "Por revisar" es la franja ámbar de siempre con un botón "Revisar", no una fila con flecha | Es la misma forma que los demás avisos de Inicio, y el botón se entiende mejor con letra grande |
| `Por revisar` | Con letra grande los dos botones se apilan. El formulario muestra arriba el banco y la terminación | Los textos no se parten, y la terminación hace falta para elegir la tarjeta |
| `Por revisar` | Una cancelación dice "Cancelación" junto a la fecha, y "Completar" abre una devolución | Es el mismo diseño de los demás casos, y el motivo puede ser otro, como una tarjeta no registrada |
| `Inicio` | Con alguna cancelación, el aviso dice "notificaciones" y suma solo las compras | Una cancelación no es gasto pendiente |
| `Detalle y MSI` | Una compra cancelada lleva el monto tachado, una frase que lo explica y solo "Borrar compra" | No hay nada más que hacer con ella |

**Modo demo.** La franja es permanente. En `Ajustes`, "Modo demo" reemplaza al nombre y el correo, el aviso no muestra fecha de aceptación y no se ofrece borrar la cuenta, porque el demo no usa Google y se borra solo.

## Color

| Token | Uso |
|---|---|
| `background`, `surface` | Fondo de la pantalla y de las tarjetas |
| `text`, `textMuted` | Texto principal y secundario |
| `primary`, `onPrimary` | Botón principal, enlaces, selección y progreso, con su texto |
| `primaryStrong` | Botón presionado y texto sobre `primarySoft` |
| `primarySoft`, `neutralSoft` | Fondo de iconos, etiquetas y avisos que no son alertas |
| `border`, `buttonBorder`, `inputBorder` | Borde de tarjetas, de botones secundarios y de campos |
| `dangerStrong` | Botón `danger` presionado |
| `danger` | Alertas graves y errores, y acciones destructivas: cerrar otra sesión, revocar o borrar |
| `warning`, `warningSoft` | Alertas que piden atención, como "Por revisar" o "Cerca del límite" |

**Rojo y ámbar nunca van solos.** Una alerta lleva siempre un icono o un texto que se entienda sin ver el color, y una acción destructiva dice qué hace. Ninguno de los dos se usa como decoración.

## Tipografía

La letra es Manrope, con pesos 400, 600 y 700. La única excepción es el botón de Google. Se carga al abrir la app; si falla, se usa la letra del sistema con los mismos pesos.

| Estilo | Uso |
|---|---|
| `amount` | Gasto del corte |
| `hero`, `lead` | Nombre de la app y presentación, en la bienvenida |
| `title` | Título de la pantalla |
| `subtitle` | Título de un estado, nombre de una cuenta y montos medianos |
| `heading`, `bodyStrong`, `body` | Título de una tarjeta, dato importante y texto |
| `description` | Texto largo o explicación debajo de un título |
| `button`, `label` | Botones, y etiquetas de campos o botones pequeños |
| `small`, `caption` | Texto de apoyo |
| `tab`, `google` | Etiquetas de la barra, y el botón de Google |

En columnas de montos, usar `fontVariant: ['tabular-nums']` para que las cifras se alineen.

## Espacio y forma

- Margen lateral `large` (20 pt), o `extraLarge` (28 pt) en `Bienvenida` y `Aviso actualizado`, que no tienen barra ni botón de regreso. Entre tarjetas, `medium` (16 pt); entre botones apilados, `compact` (12 pt).
- Radio según el elemento: `card`, `banner`, `button`, `control` (campos y botones dentro de una tarjeta) y `badge`.
- Un solo botón principal por grupo de acciones. El destructivo nunca va primero sin una pantalla que explique qué se borra.
- Iconos de línea, con trazo de 2 pt, en el estilo de [Lucide](https://lucide.dev) (licencia ISC). Vienen de `lucide-react-native`, importados de uno en uno (`lucide-react-native/icons/bell`) para no cargar toda la biblioteca. Expo ya no recomienda `@expo/vector-icons`.

## Estados

- **Carga:** indicador y una frase. Si tarda más de 5 segundos, explicar que el servidor está iniciando.
- **Vacío:** qué aparecerá ahí y, si ya existe en la app, la acción para empezar.
- **Error:** qué pasó y qué hacer, en lenguaje claro y sin códigos técnicos. Con "Reintentar" solo si reintentar puede servir. Un correo no autorizado, una reautenticación cancelada o con otra cuenta y un borrado fallido usan la misma pantalla, con su propio texto y acción.

Las tres viven en [`StatusView`](../../mobile/src/ui/StatusView.tsx). Cancelar el login no es un error: la bienvenida lo explica en una franja, igual que una sesión que terminó.

## Accesibilidad

- **Contraste:** 4.5:1 en textos, y 3:1 en bordes de campos e iconos que informan. Una prueba lo comprueba para las combinaciones permitidas; al usar una nueva, agregarla.
- **Área táctil:** al menos 44 × 44 pt. Los botones más bajos de los mockups, como "Cerrar", y los que son solo texto, como "Borrar mi cuenta" o "Leer el aviso completo", la completan con `hitSlop`, sin encimarse con otro control.
- **Texto grande:** no limitar el tamaño que elige la persona. Usar `minHeight` en lugar de `height`, y permitir que el contenido se desplace.
- **VoiceOver:** títulos con `accessibilityRole="header"`; los botones que solo tienen icono llevan etiqueta; los iconos decorativos se ocultan; los cambios de estado se anuncian.
- **Terminaciones de tarjeta:** leer "terminación 111", no los puntos.
