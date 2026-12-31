# ADR 0017: token de captura

- **Estado:** aceptado por el dueño el 29 de diciembre de 2026
- **Fecha:** 29 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

Atajos envía las notificaciones del banco sin que nadie abra la app, a veces con el teléfono bloqueado. No puede entrar con Google ni renovar una sesión. La captura necesita saber de quién es cada notificación y escribir sin una sesión, justo el caso que el [ADR 0011](0011-borrado-de-cuenta-entre-modulos.md) dejó para revisar.

## Decisión

**Un token propio, que solo identifica.** Es `cdg_ing_` más 256 bits aleatorios, y la base guarda solo su hash SHA-256. No es un JWT: ninguna ruta de la app lo acepta, y la de la captura no aceptará un token de acceso.

**Vive en `auth`.** Depende de la reautenticación, la lista de correos, los eventos de seguridad y el borrado de la cuenta, que ya están ahí. `ingestion` lo usará por la interfaz pública `CaptureTokens`, sin conocer el hash ni la tabla.

**Una fila por usuario.** La llave de `ingestion_tokens` es el usuario, así que la base impide que haya dos. Crear otro borra el anterior, y revocar borra la fila. No hay tokens revocados que guardar ni purgar: el historial está en los eventos de Seguridad.

**Crearlo pide un login reciente con Google** ([ADR 0006](0006-reautenticacion.md)). Revocarlo no: quien sospecha debe poder detenerlo de inmediato.

**No vence.** Deja de servir al revocarlo, al crear otro, al borrar la cuenta o al retirar el correo de la lista. No depende de la sesión que lo creó: cerrarla no lo afecta, y la pantalla lo dice.

**Cada uso, en la transacción de la escritura:**

1. Compara el formato, sin usar la base.
2. Busca al usuario por el hash.
3. Bloquea al usuario con `FOR NO KEY UPDATE`, antes que cualquier otra cosa, como pide el ADR 0011.
4. Ya con el bloqueo, comprueba que el correo siga en la lista y que el token siga siendo ese, y guarda la fecha de uso.

Así, borrar la cuenta, revocar o reemplazar el token esperan a que termine una captura en curso. Si terminan antes, la captura no encuentra el token y no escribe nada.

**Retirar un correo rechaza el token sin borrarlo.** La lista es la que decide en cada uso, así que vuelve a servir si el correo se autoriza de nuevo.

## Alternativas

- **Ponerlo en `ingestion`:** el nombre coincide, pero `auth` tendría que publicar los permisos, los eventos y la lista de correos.
- **Un JWT sin vencimiento:** no se puede revocar sin consultar la base, y entonces no aporta nada.
- **Conservar los tokens revocados:** permitiría distinguir uno viejo de uno inventado, pero ambos reciben la misma respuesta.
- **Un vencimiento:** perdería compras sin que la persona lo note.
- **Un HMAC de cada petición:** Atajos no lo hace con facilidad, y la llave viviría en el mismo atajo.

## Consecuencias

- Quien tenga el token puede registrar compras falsas hasta que se revoque. No puede leer nada.
- Quien robe un token de acceso puede revocar el de captura, y las compras dejan de llegar. Queda un evento, y la pantalla muestra que ya no hay token.
- Copiarlo lo deja en el portapapeles del iPhone. La app pide que no pase a otros dispositivos y que se borre a los 10 minutos.
- Las capturas de un mismo usuario se hacen una por una.

## Cuándo revisarla

Si una persona necesita capturar desde dos teléfonos, o si hay una compilación nativa que pueda guardar una llave propia.
