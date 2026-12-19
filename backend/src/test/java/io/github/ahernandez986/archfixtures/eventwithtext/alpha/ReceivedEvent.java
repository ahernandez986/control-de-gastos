package io.github.ahernandez986.archfixtures.eventwithtext.alpha;

import java.util.UUID;

public record ReceivedEvent(UUID id, String text) {
}
