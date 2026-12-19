package io.github.ahernandez986.archfixtures.valid.beta.application;

import io.github.ahernandez986.archfixtures.valid.alpha.ChangedEvent;
import org.springframework.modulith.events.ApplicationModuleListener;

class ChangeListener {

	@ApplicationModuleListener
	void on(ChangedEvent event) {
	}

}
