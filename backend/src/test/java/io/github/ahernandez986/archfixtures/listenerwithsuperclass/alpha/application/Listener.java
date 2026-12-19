package io.github.ahernandez986.archfixtures.listenerwithsuperclass.alpha.application;

import io.github.ahernandez986.archfixtures.listenerwithsuperclass.alpha.ReceivedEvent;
import org.springframework.modulith.events.ApplicationModuleListener;

class Listener {

	@ApplicationModuleListener
	void on(ReceivedEvent event) {
	}

}
