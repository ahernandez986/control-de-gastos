# ADR 0015: monitoreo de errores con Sentry

- **Estado:** propuesto
- **Fecha:** 26 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

Si el backend falla en producción, el error queda en el log de Render y nadie se entera hasta que alguien lo revisa. La app maneja datos financieros, así que avisar no puede significar enviarlos a otro proveedor. Todo debe costar $0 y caber en los 512 MB de Render.

## Decisión

Los errores inesperados se envían a Sentry, que avisa al dueño por correo.

**Qué se envía.** El tipo del error y de sus causas, su lugar en el código, la versión con el commit, el entorno, la fecha, un identificador, el nivel, la plataforma y el nombre de la librería. Nunca el mensaje, porque puede citar datos.

**Cómo se garantiza.** `SentryErrorReports` arma cada evento con esa lista cerrada. La librería no recibe la excepción, y antes de enviar se copia solo lo permitido a un evento nuevo, por si una versión futura agrega algo. Las pruebas leen los bytes que recibe un servidor local.

**Qué se reporta.** Los errores que ninguna parte del código esperaba en una petición, los que impiden guardar un login, los de la purga y los de los eventos entre módulos. Quedan fuera los pocos 500 que Spring responde por su cuenta, como una respuesta que no se puede escribir en JSON. Un rechazo esperado, como un 401 o un 404, no es un error, ni tampoco un teléfono que pierde la conexión.

**Límite.** El mismo error se envía una vez por hora.

**Solo la librería base,** `io.sentry:sentry`. El starter de Spring agrega por su cuenta la URL, los encabezados y el usuario de cada petición, y habría que apagarlos uno por uno.

**Apagado sin DSN.** Así corre en local, en las pruebas y en CI. Trazas, repetición de sesiones y envío de logs no se activan.

### Plan gratuito, consultado el 26 de diciembre de 2026

| Dato | Valor | Fuente |
|---|---|---|
| Costo y usuarios | $0, un usuario | [Precios](https://sentry.io/pricing/) |
| Errores al mes | 5,000. Al llegar al límite deja de recibir, sin cobrar | [Precios](https://sentry.io/pricing/) |
| Alertas | Por correo | [Precios](https://sentry.io/pricing/) |
| Conservación | 30 días, y hasta 14 más en respaldos | [Plazos](https://docs.sentry.io/security-legal-pii/security/data-retention-periods/) y [seguridad](https://sentry.io/security/) |
| Región | Estados Unidos (Iowa), donde ya están Render y Neon. No se puede cambiar después | [Regiones](https://docs.sentry.io/organization/data-storage-location/) |

## Alternativas

- **Revisar el log de Render:** no cuesta nada, pero depende de acordarse.
- **Un correo propio desde el backend:** exige un proveedor de correo, sus claves y código para agrupar errores repetidos.
- **OpenTelemetry y Grafana:** sirven para medir tiempos y tráfico. Con muy pocos usuarios no responden una pregunta real, y suman un agente y memoria. El dueño los quitó del proyecto el 26 de diciembre de 2026.
- **Sentry instalado por cuenta propia:** necesita mucha más memoria que el servidor de la app.

## Consecuencias

- Hay un proveedor más, y el aviso de privacidad pasa a la versión 4.
- Sin el mensaje, algunos errores cuestan más de investigar. El tipo, la línea y el commit suelen bastar.
- **No avisa** si el servidor está caído, sin memoria o no arranca, ni si se agota la cuota.
- Los límites viven en memoria: un reinicio puede repetir un aviso.
- Quien conozca el DSN puede enviar errores falsos y agotar la cuota. No puede leer nada.
- **Memoria:** con 1 CPU, el límite de 512 MB y las mismas peticiones, sin la caché AOT: 199 MB antes de agregar la librería, 187 MB con ella apagada y 191 MB enviando errores. La diferencia es menor que la variación entre arranques, que tardaron lo mismo.

## Cuándo revisarla

Si Sentry cambia su plan gratuito, si los avisos no bastan para resolver un error, o si hace falta saber que el servidor está caído.
