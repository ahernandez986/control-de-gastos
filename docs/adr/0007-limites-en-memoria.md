# ADR 0007: límites de intentos en memoria

- **Estado:** propuesto
- **Fecha:** 21 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

El inicio de login, el canje, la renovación y el demo aceptan peticiones sin un token de acceso. Sin límites, permiten probar códigos, crear usuarios demo en masa o agotar las horas gratuitas de Neon.

Hay una sola instancia, sin Redis ([ADR 0003](0003-lo-que-se-dejo-fuera.md)), y el dueño decidió que la IP nunca se guarda.

La IP tampoco es un dato firme. El backend ve la del proxy de Render y depende de `X-Forwarded-For`, que el cliente puede mandar con valores falsos. Un [artículo de Render](https://render.com/articles/how-render-handles-ddos-attacks) indica confiar en ese encabezado a través del proxy, pero en [su comunidad](https://community.render.com/t/ip-whitelisting/13292) reportan que los valores enviados por el cliente no se filtran.

## Decisión

Contadores de Bucket4j guardados en una caché de Caffeine, con tamaño máximo y vencimiento. Hay tres niveles, y una petición debe pasar todos los que le apliquen:

| Nivel | Se aplica a | Depende de la IP |
|---|---|---|
| Por IP | Inicio de login, canje, renovación y demo | Sí |
| Global | Inicio de login, canje, renovación y demo | No |
| Por usuario o sesión | Renovación, y las rutas que ya conocen al usuario | No |

- **Se revisan en ese orden.** El formato, la IP y el límite global van antes de consultar la base. Una petición rechazada por IP no gasta el límite global; si lo hiciera, una sola IP podría dejar fuera a todos.
- En la renovación, el límite por sesión va después de buscar el token, porque es opaco y antes no se sabe de qué sesión es. El reúso se detecta primero: un token ya rotado revoca la sesión aunque el límite esté agotado, y el límite solo se aplica a los tokens vigentes.
- **El límite por IP es una ayuda, no la defensa principal.** Las que no se pueden evadir cambiando un encabezado son la global y la de usuario o sesión, más el tope de 50 demos activos.
- Nunca se toma el primer valor de `X-Forwarded-For`, porque lo puede escribir el cliente. La tarea 2.10 mide en Render qué agrega su proxy y configura solo esa parte.
- Al superar un límite, la API responde 429 con Problem Details y `Retry-After`.
- La IP solo existe en memoria. No va a la base, a logs ni a métricas.
- El tope de 50 demos se cuenta de forma atómica, para que varias altas simultáneas no lo pasen.
- El demo permite 3 altas por hora por IP. Las demás cifras se fijan en la tarea 2.10.

**Dependencias:** Bucket4j 8.23.0, solo su núcleo, y Caffeine 3.3.1, que ya fija Spring Boot. No se usa el módulo de Bucket4j para Caffeine: está pensado para su API de almacenamiento compartido y se compila contra Caffeine 2.9.3. Una caché de contadores locales basta.

## Alternativas

- **Redis:** contadores compartidos que sobreviven a un reinicio. No hay varias instancias que coordinar.
- **Contadores en PostgreSQL:** sobreviven, pero cada intento abusivo despertaría a Neon, justo lo que se quiere evitar, y habría que guardar la IP.
- **Un contador propio:** pocas líneas, con errores fáciles de concurrencia y de cambio de ventana.
- **El firewall de Render o de Cloudflare:** detiene ataques de red, pero no conoce usuarios ni sesiones. Uno propio en Cloudflare exige un dominio de pago.

## Consecuencias

- Los contadores se reinician con cada despliegue o cuando el servicio despierta ([RA-03](../threat-model.md#ra-03-límites-por-ip-que-dependen-del-proxy-de-render)). El tope de demos activos no, porque cuenta filas en la base.
- Un ataque puede agotar un límite global y dejar fuera a usuarios legítimos por un rato. Se prefiere eso a agotar la cuota del mes.
- Con 3 altas por hora por IP, 17 IP pueden llenar los 50 lugares del demo y dejarlo sin servicio hasta 24 horas.
- Personas detrás de una misma red comparten el límite por IP.
- La caché tiene tamaño máximo, así que un ataque con muchas IP no agota la memoria. A cambio, puede expulsar contadores; el límite global sigue contando.

## Cuándo revisarla

Si hay más de una instancia, o si Render documenta un encabezado con la IP que el cliente no pueda alterar.
