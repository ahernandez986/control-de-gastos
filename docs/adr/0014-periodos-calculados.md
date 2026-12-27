# ADR 0014: periodos calculados y numerados

- **Estado:** aceptado el 27 de diciembre de 2026, al cerrar la Fase 3
- **Fecha:** 23 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

Cada compra pertenece a un periodo, y sus fechas cambian después: el corte es estimado hasta que el usuario confirma el real, puede corregirlo y puede cambiar el día de corte de su cuenta. Además, el usuario puede mover una compra al siguiente periodo, y desde la Fase 4 cada mensualidad apuntará a uno. Neon es gratuito y conviene consultarlo poco.

## Decisión

**Los periodos se calculan, no se guardan.** Solo se guarda lo que no se puede deducir: la fecha de inicio de la cuenta, sus reglas de corte y los cortes confirmados. `PeriodSchedule`, en Java puro, obtiene de ahí cualquier periodo. Una compra guarda su fecha, no su periodo.

**Cada periodo tiene un número por cuenta**, desde el 1, que no cambia aunque cambien sus fechas. Es lo que guardan los cortes confirmados y las compras movidas a mano. Las mensualidades tampoco se guardan: se calculan desde el periodo de su compra.

**Cada regla de corte dice desde qué periodo aplica.** Al cambiarla, los periodos cerrados conservan la anterior. El abierto termina en el primer corte de la regla nueva que sea hoy o después. Cambiarla otra vez en el mismo periodo reemplaza la regla.

**Un corte confirmado** no puede ser futuro ni cruzarse con el anterior o el siguiente. Quitarlo exige lo mismo de su estimado. Si está a 7 días o menos del día nominal, es ese corte movido por un día inhábil. Si está más lejos, el banco cerró con otro día: el pago cuenta desde ese corte y el siguiente es el primero que venga. Todo se deduce, así que quitar la confirmación lo deshace.

**Un periodo confirmado para hoy ya está cerrado:** una regla nueva empieza en el siguiente.

**Los días inhábiles son un archivo** del backend, `bank-holidays.txt`, con el enlace al texto oficial. Un año sin fechas solo salta fines de semana, y sus periodos lo indican.

**Las categorías del MVP son una lista cerrada** en el contrato, sin tabla ni ruta. Una compra sin categoría elegida la deja vacía, en lugar de "Otros", para no perder si alguien la eligió.

## Alternativas

- **Guardar cada periodo en una tabla:** consultas más sencillas, pero alguien debe crear los nuevos sin tareas programadas ([ADR 0009](0009-purga-sin-sondeo.md)), y cada corrección debe reescribir periodos y compras sin equivocarse.
- **Identificar el periodo por su mes:** más legible, pero un cambio de día puede dar dos cortes en un mes o ninguno, y un corte puede caer en el mes anterior o en el siguiente.
- **Tablas para días inhábiles y categorías:** agregan consultas y migraciones para datos que solo cambian con una versión nueva.

## Consecuencias

- Corregir un error de cálculo corrige también los totales anteriores, casi siempre sin migrar datos. Lo mismo pasa al publicarse un calendario: puede mover cortes estimados, nunca los confirmados.
- Confirmar un corte no toca ninguna compra. Para decir cuáles cambiaron, se comparan los periodos antes y después.
- Encontrar el periodo de una fecha recorre los anteriores, uno por mes. Con años de uso son decenas de sumas en memoria.
- Si el banco cambia su día de corte, el periodo de transición puede salir más largo o más corto que el real. Confirmar el corte lo corrige, junto con los siguientes.
- Si la regla cambia durante el primer periodo, se vuelve a decidir si es parcial. Es lo correcto si se capturó mal el día; si lo cambió el banco, puede decir "parcial" sin serlo. Se prefiere eso a dar por completo un total que no lo está.
- El calendario se actualiza cada año con un PR ([CONTRIBUTING.md](../../CONTRIBUTING.md#bank-holidays)).
- Categorías propias, previstas para la v2, sí necesitarán una tabla. Los códigos guardados seguirán sirviendo.

## Cuándo revisarla

Si un banco usa una regla que no dependa de un día del mes, o al agregar categorías propias.
