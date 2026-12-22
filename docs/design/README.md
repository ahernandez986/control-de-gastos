# Guía visual

Cómo se ve Control de Gastos y qué reglas sigue cada pantalla. Los valores viven en [`mobile/src/theme/`](../../mobile/src/theme/tokens.ts): las pantallas los importan y nunca escriben un color o un tamaño a mano.

Los mockups miden 390 pt de ancho y están al doble de tamaño. **Todos los nombres, montos, fechas y terminaciones son inventados.**

## Pantallas

| Archivo | Origen |
|---|---|
| `Bienvenida`, `Inicio`, `Movimientos`, `Detalle y MSI`, `Por revisar`, `Tarjetas`, `Nueva cuenta`, `Seguridad` | Mockups del dueño |
| `Ajustes` | Propuesta de la tarea 2.2, solo con lo que existe en la Fase 2 |
| `Aviso de privacidad`, `Aviso actualizado` | Propuesta. El texto es de muestra; el definitivo se escribe en la tarea 2.12 |
| `Borrar cuenta`, `Confirmar borrado` | Propuesta. Entre una y otra, Google pide entrar de nuevo |
| `Carga`, `Vacio`, `Error` | Propuesta de los tres estados. `Vacio` muestra también la franja del modo demo |

### Diferencias con los mockups

Donde un mockup y esta lista no coinciden, vale la lista.

| Mockup | Qué cambia | Por qué |
|---|---|---|
| `Bienvenida` | La "G" del botón de Google va con sus colores oficiales sobre fondo blanco | Lo exigen las [reglas de marca de Google](https://developers.google.com/identity/branding-guidelines). Se aplica en la tarea 2.15 |
| `Detalle y MSI` | "Registrar devolución" va en `primary`, no en rojo | No es una alerta ni destruye datos |
| `Nueva cuenta` | El borde de los campos usa `inputBorder`, más oscuro | El original tiene un contraste de 1.36:1 y se necesita 3:1 |
| `Seguridad` | La tarjeta "Conexión con Atajos" no se muestra | Llega en la Fase 5 |

## Color

| Token | Uso |
|---|---|
| `background`, `surface` | Fondo de la pantalla y de las tarjetas |
| `text`, `textMuted` | Texto principal y secundario |
| `primary`, `onPrimary` | Botón principal, enlaces, selección y progreso, con su texto |
| `primaryStrong` | Botón presionado y texto sobre `primarySoft` |
| `primarySoft`, `neutralSoft` | Fondo de iconos, etiquetas y avisos que no son alertas |
| `border`, `buttonBorder`, `inputBorder` | Borde de tarjetas, de botones secundarios y de campos |
| `danger` | Alertas graves y errores, y acciones destructivas: cerrar otra sesión, revocar o borrar |
| `warning`, `warningSoft` | Alertas que piden atención, como "Por revisar" o "Cerca del límite" |

**Rojo y ámbar nunca van solos.** Una alerta lleva siempre un icono o un texto que se entienda sin ver el color, y una acción destructiva dice qué hace. Ninguno de los dos se usa como decoración.

## Tipografía

La letra es Manrope, con pesos 400, 600 y 700. Se carga al abrir la app; si falla, se usa la letra del sistema con los mismos pesos.

| Estilo | Uso |
|---|---|
| `amount` | Gasto del corte |
| `hero`, `lead` | Nombre de la app y presentación, en la bienvenida |
| `title` | Título de la pantalla |
| `heading`, `bodyStrong`, `body` | Título de una tarjeta, dato importante y texto |
| `button`, `label` | Botones, y etiquetas de campos o botones pequeños |
| `small`, `caption` | Texto de apoyo |

En columnas de montos, usar `fontVariant: ['tabular-nums']` para que las cifras se alineen.

## Espacio y forma

- Margen lateral `large` (20 pt), o `extraLarge` (28 pt) en pantallas sin tarjetas ni barra. Entre tarjetas, `medium` (16 pt).
- Radio según el elemento: `card`, `banner`, `button`, `control` (campos y botones dentro de una tarjeta) y `badge`.
- Un solo botón principal por grupo de acciones. El destructivo nunca va primero sin una pantalla que explique qué se borra.
- Iconos de línea, con trazo de 2 pt, en el estilo de [Lucide](https://lucide.dev) (licencia ISC). La biblioteca se elige en la tarea 2.15; `react-native-svg` funciona en Expo Go, y Expo ya no recomienda `@expo/vector-icons`.

## Estados

- **Carga:** indicador y una frase. Si tarda más de 5 segundos, explicar que el servidor está iniciando.
- **Vacío:** qué aparecerá ahí y, si ya existe en la app, la acción para empezar.
- **Error:** qué pasó y qué hacer, en lenguaje claro y sin códigos técnicos. Con "Reintentar" solo si reintentar puede servir.

## Accesibilidad

- **Contraste:** 4.5:1 en textos, y 3:1 en bordes de campos e iconos que informan. Una prueba lo comprueba para las combinaciones permitidas; al usar una nueva, agregarla.
- **Área táctil:** al menos 44 × 44 pt. Los botones más bajos de los mockups, como "Cerrar", la completan con `hitSlop`, sin encimarse con otro control.
- **Texto grande:** no limitar el tamaño que elige la persona. Usar `minHeight` en lugar de `height`, y permitir que el contenido se desplace.
- **VoiceOver:** títulos con `accessibilityRole="header"`; los botones que solo tienen icono llevan etiqueta; los iconos decorativos se ocultan; los cambios de estado se anuncian.
- **Terminaciones de tarjeta:** leer "terminación 111", no los puntos.
