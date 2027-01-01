# Conectar Atajos

Atajos envía a tu cuenta cada notificación de tu banco, y la app registra la compra. Funciona con Banamex y Banorte.

Antes de empezar necesitas:

- Un iPhone con iOS 27.
- Haber entrado con Google. El demo no puede conectarse.
- Tu tarjeta registrada en "Tarjetas", con su terminación. En Banorte, también la de la cuenta. Sin eso, la compra queda en "Por revisar".

La app muestra estos mismos pasos en **Ajustes → Conectar Atajos → Ver cómo conectar Atajos**, con la dirección de tu servidor lista para copiar.

> **No compartas el atajo.** Contiene tu token. Quien lo tenga puede registrar compras falsas, o cancelar una si conoce su terminación, monto y comercio. No puede ver tus movimientos. Si crees que alguien lo tiene, revócalo en "Conectar Atajos" y revisa también tus compras canceladas.

## 1. Crea el atajo

1. Abre la app Atajos y crea un atajo.
2. Agrega la acción **Obtener contenido de URL**. Si el botón "+" abre un cuadro para describir el atajo, usa "Editar" y después "Buscar".
3. Pega la dirección que copiaste en la app. Termina en `/api/v1/ingestions`.

## 2. Configura el envío

En las opciones de la acción, elige el método **POST** y el cuerpo **JSON**. Agrega dos campos de texto:

| Campo | Valor |
|---|---|
| `source` | `BANAMEX_APP` o `BANORTE_APP`, según tu banco |
| `body` | `Prueba de conexión` |

## 3. Agrega tu token

1. En "Conectar Atajos", toca **Crear token** y confirma tu identidad con Google.
2. Toca **Copiar token**. Se muestra una sola vez y se borra del portapapeles a los 10 minutos.
3. En la acción, agrega un encabezado:

| Encabezado | Valor |
|---|---|
| `Authorization` | `Bearer`, un espacio y tu token |

Solo hay un token activo. Si creas otro, el anterior deja de funcionar y tienes que cambiarlo en todos tus atajos.

## 4. Prueba la conexión

Ejecuta el atajo. Si responde `IGNORED`, la conexión funciona: el servidor recibió el texto y no guardó nada, porque no trae un monto. "Conectar Atajos" muestra la hora en "Último uso".

Si el servidor estaba dormido, la primera respuesta tarda cerca de 40 segundos.

La prueba comprueba la dirección y el token, no la automatización. Esa se comprueba con la primera notificación de tu banco.

## 5. Conecta tu banco

1. Agrega al atajo la automatización que se ejecuta al recibir una notificación.
2. Elige **la app de tu banco, no Wallet**. Con Apple Pay avisan las dos, y la compra se repetiría.
3. En `body`, cambia "Prueba de conexión" por el mensaje de la notificación. No uses el título.
4. En la privacidad del atajo, permite que se ejecute con el iPhone bloqueado.

Para tu segundo banco, duplica el atajo, cambia `source` y elige la otra app. El token es el mismo.

## Qué esperar

- **Lo que no se pueda registrar solo** espera en "Por revisar", con su motivo.
- **Una compra que también registras a mano aparece dos veces.** Borra una.
- **Algunas compras no llegan.** Pasa sin señal o si iOS omite la notificación, y Atajos no lo intenta de nuevo. Compara tus movimientos con los de tu banco y registra a mano lo que falte.

## Si algo falla

| Qué ves | Qué hacer |
|---|---|
| Un error `401` | El token no funciona. Revisa que haya un espacio después de `Bearer`, o crea otro |
| Un error `400` | Revisa los nombres `source` y `body`, y que `source` esté en mayúsculas |
| Un error `429` | Hubo demasiados envíos. Espera 10 minutos. Si sigue, llegaste al máximo de 200 notificaciones del día. Lo que se rechazó no llega después: regístralo a mano. Si no enviaste tantas, revoca el token |
| Siempre responde `IGNORED` y no llegan compras | `body` todavía dice "Prueba de conexión". Cámbialo por el mensaje de la notificación |
| Responde `PENDING` | Llegó y espera en "Por revisar" |
| "Último uso" no cambia después de una compra | Repite la prueba del paso 4. Si responde `IGNORED`, iOS no ejecutó el atajo: revisa la app elegida y el permiso con el iPhone bloqueado |

Para dejar de capturar, revoca el token en "Conectar Atajos" y borra los atajos.
