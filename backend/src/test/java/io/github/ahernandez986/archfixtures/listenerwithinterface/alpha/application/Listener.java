package io.github.ahernandez986.archfixtures.listenerwithinterface.alpha.application;

import io.github.ahernandez986.archfixtures.listenerwithinterface.alpha.ReceivedEvent;
import org.springframework.modulith.events.ApplicationModuleListener;

class Listener {

	@ApplicationModuleListener
	void on(ReceivedEvent event) {
	}

}
