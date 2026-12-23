# ADR 0013: valores propios de cada app en la configuración

- **Estado:** aceptado el 23 de diciembre de 2026, al cerrar la plantilla del login
- **Fecha:** 23 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

El login se convertirá en una plantilla para otras apps ([issue #85](https://github.com/ahernandez986/control-de-gastos/issues/85)). Hoy el código fija lo que identifica a esta: `iss` y `aud`, el prefijo del token de renovación y las cifras de los límites. Copiarlo obligaría a editar clases de seguridad.

En la tarea 2.6 el dueño decidió nombres fijos para `iss` y `aud`, sin la dirección de Render. Este ADR cambia **dónde** se escriben, no sus valores. Complementa los ADR [0004](0004-emision-propia-de-tokens.md), [0005](0005-llaves-es256-y-rotacion.md) y [0007](0007-limites-en-memoria.md), que siguen vigentes.

## Decisión

Los valores viven en `application.yml`, en `auth.tokens` y `auth.limits`, con los mismos que ya estaban en producción.

- **No son variables de Render.** Cambiarlos exige un PR, con sus pruebas y revisión. Spring también aceptaría una variable de entorno con ese nombre; no se usa.
- **Un valor vacío, ausente o inválido impide arrancar.** Render conserva entonces la versión anterior. Un nombre de límite mal escrito también lo impide, porque Spring lo ignoraría.
- **Cada periodo dura entre un minuto y un día,** y sin unidad se lee en minutos. Spring lo leería en milisegundos, y el límite casi desaparecería.
- **`iss` y `aud` son nombres simples,** en minúsculas. No nombran el entorno: eso lo distingue la llave.
- **El prefijo se repite en el contrato, la app y gitleaks,** que no pueden leer `application.yml`. Una prueba compara los cuatro.
- **`auth` no depende de ningún otro módulo,** y una prueba lo exige.

## Alternativas

- **Variables de entorno:** permiten cambiar sin desplegar código, pero son otros valores que copiar a mano, y uno equivocado dejaría sin efecto un límite sin que nadie lo revise.
- **Dejarlos en el código:** cada app nueva tendría que editar las clases que firman y validan los tokens.
- **Generar el contrato y la app desde un solo archivo:** evita repetir el prefijo, a cambio de otra herramienta. La prueba basta.

## Consecuencias

- **Cambiar `iss` o `aud` no cierra sesiones:** los tokens de acceso dejan de servir y la app renueva.
- **Cambiar el prefijo sí las rompe.** La renovación responde 400, que la app no interpreta como sesión cerrada, y la persona queda dentro sin poder usarla. Tampoco revoca nada, así que no sirve para cerrar sesiones en un incidente. En una app en uso no se cambia.
- **Los nombres no sustituyen a la llave.** Dos apps nunca comparten llave de firma, cliente de Google ni base de datos. Si compartieran la llave por error, `iss` y `aud` todavía rechazarían los tokens de la otra, siempre que tengan nombres distintos.

## Cuándo revisarla

Si un entorno necesita cifras distintas, o si otro servicio verifica estos tokens.
