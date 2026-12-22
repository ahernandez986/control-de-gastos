# ADR 0006: reautenticación con una sesión efímera

- **Estado:** propuesto
- **Fecha:** 21 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

Borrar la cuenta o crear un token de Atajos exige un login reciente, para que alguien con el teléfono desbloqueado o un token robado no pueda hacerlo.

El problema es forzar ese login. Google solo documenta `none`, `consent` y `select_account` en [`prompt`](https://developers.google.com/identity/openid-connect/openid-connect), no menciona `max_age`, y `auth_time` exige pedirlo y activarlo en la consola. Si Safari ya tiene una sesión de Google, un login normal termina sin pedir nada.

La tarea 2.1 lo probó en un iPhone con Expo Go ([resultado](../ai-team.md#reautenticación-con-sesión-efímera-tarea-21)):

- con una sesión efímera de iOS, Google pidió correo y contraseña en los cuatro intentos;
- sin ella, entró sin pedir la contraseña;
- `auth_time` nunca llegó.

## Decisión

**Opción A: sesión efímera y login completo con Google.**

1. La app, con su sesión vigente, pide empezar la reautenticación.
2. El backend crea una solicitud ligada al usuario y a la sesión, con su propio `nonce`.
3. La app abre el login con `openAuthSessionAsync` y `preferEphemeralSession`, que no comparte cookies con Safari.
4. El backend acepta el ID token solo si el `nonce` es el de esa solicitud, el `sub` de Google es el del usuario de la sesión y el `iat` es de hace menos de 5 minutos.
5. Entrega un permiso de **un solo uso**, vigente 5 minutos, que solo sirve para ese usuario y esa sesión.

Otro `sub`, un `nonce` distinto, un permiso vencido o un login cancelado no cambian nada. No se depende de `auth_time`. El `iat` por sí solo no prueba un login nuevo, porque Google lo pone al emitir el token; lo que obliga a entrar de nuevo es la sesión efímera.

## Alternativas

- **Opción C, el respaldo si la prueba fallaba:** no fue necesaria. Se retoma solo con aprobación del dueño, si iOS o Google cambian este comportamiento.
- **Confiar en `prompt=login` o `max_age`:** Google no los documenta, así que podrían ignorarse sin aviso.
- **Exigir `auth_time`:** sería la prueba correcta, pero no llegó en ningún intento.
- **Face ID en la app:** cómodo, pero lo comprueba el teléfono. El backend tendría que creerle a la app, y quien tenga el token puede llamar a la API sin ella.
- **Contraseña o código propio:** contradice la decisión de no guardar contraseñas.

## Consecuencias

- El usuario escribe sus credenciales de Google, o deja que el Llavero las llene, en acciones que casi nunca hace.
- **El backend no puede probar que la contraseña se escribió de nuevo.** La sesión efímera la abre la app, y un cliente modificado podría omitirla. Se acepta como [RA-04](../threat-model.md#ra-04-el-backend-no-puede-probar-que-la-contraseña-se-escribió-de-nuevo). Aun así, quien solo robe un token no puede completar el login de Google con el mismo `sub`.
- El demo no reautentica: no tiene cuenta de Google ni ofrece borrar la cuenta.
- La reautenticación depende de un comportamiento de iOS que las pruebas automáticas no ven. Se repite a mano en la tarea 2.17 y al cambiar de versión de Expo SDK.

## Cuándo revisarla

Si Google empieza a entregar `auth_time`, exigirlo cerraría RA-04. También al tener compilación nativa.
