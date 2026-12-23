# ADR 0010: navegación con Expo Router

- **Estado:** aceptado el 23 de diciembre de 2026, al cerrar la Fase 2
- **Fecha:** 21 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

La app tiene hoy una sola pantalla. La Fase 2 agrega bienvenida, aviso de privacidad, inicio, ajustes, seguridad y borrado de cuenta, y las fases siguientes sumarán más. Hace falta navegar, separar lo que se ve con y sin sesión, y funcionar en Expo Go, sin código nativo propio.

## Decisión

**Expo Router**, en la versión que fija el SDK 58 (`~58.1.1`), instalado con `npx expo install`.

- Las rutas viven en `mobile/src/app/` y solo componen pantallas. La lógica queda en carpetas por función, como `session/`, para probarla sin navegación.
- Las pantallas con y sin sesión se separan con [rutas protegidas](https://docs.expo.dev/router/advanced/protected/) (`Stack.Protected`). Al cerrarse la sesión, la app regresa a la bienvenida.
- **Las rutas protegidas ordenan la interfaz; no son un control de seguridad.** La propia documentación de Expo lo advierte. Cada permiso se comprueba en el backend.
- El regreso del login lo recibe `openAuthSessionAsync`, que abrió el navegador, y no una pantalla. La app comprueba el `state` antes de canjear el código. Una dirección externa que abra la app nunca inicia sesión ni ejecuta una acción por sí sola.
- Las rutas no llevan tokens, códigos ni correos en sus parámetros.

## Alternativas

- **React Navigation directamente:** más control, a cambio de declarar a mano rutas, tipos y enlaces.
- **Cambiar de pantalla con estado, sin librería:** alcanza para dos pantallas. Con más, hay que rehacer el gesto de regresar, el historial y los anuncios de VoiceOver.
- **Esperar al SDK 59:** npm todavía lo publica como `next`. La versión del SDK debe ser la que soporta Expo Go en la App Store, y cambiarla es una tarea aparte.

## Consecuencias

- Cambia el punto de entrada de la app y se agregan dependencias, entre ellas `react-native-screens`, todas incluidas en Expo Go.
- El nombre de un archivo es una dirección: moverlo cambia la ruta.
- Las pruebas existentes de `App.tsx` se adaptan en la tarea 2.15.
- La versión del router queda atada a la del SDK, igual que las demás librerías de Expo.

## Cuándo revisarla

Al tener compilación nativa, cuando el regreso del login use solo el esquema propio.
