package io.github.ahernandez986.archfixtures.listenerwithinterface.alpha;

public record ReceivedNotification(String text) implements ReceivedEvent {
}
