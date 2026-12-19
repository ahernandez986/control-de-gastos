package io.github.ahernandez986.outboxprobe;

import java.util.UUID;

/** Technical event that only exists in tests. */
public record ProbeEvent(UUID id) {
}
