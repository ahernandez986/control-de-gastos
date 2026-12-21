# Registros de decisiones de arquitectura (ADR)

Cada ADR explica una decisión que cuesta revertir: el contexto, lo que se decidió, las alternativas y sus consecuencias. Para proponer un cambio grande antes de decidirlo, usa un [RFC](../rfc/0000-template.md).

| ADR | Decisión | Estado |
|---|---|---|
| [0001](0001-monolito-modular.md) | Monolito modular con Spring Modulith | Aceptado |
| [0002](0002-arquitectura-hexagonal.md) | Arquitectura hexagonal dentro de cada módulo | Aceptado |
| [0003](0003-lo-que-se-dejo-fuera.md) | Sin microservicios, Kubernetes, Redis ni NATS | Aceptado |

## Cómo escribir uno

1. Copia la estructura de un ADR existente con el siguiente número libre.
2. Usa el estado **Propuesto** mientras se discute en su PR. El dueño lo acepta al fusionarlo.
3. Un ADR aceptado no se edita: si la decisión cambia, escribe otro que lo **reemplace** y enlázalos.

Una regla de ArchUnit que estorba se cambia con un ADR, nunca desactivándola.
