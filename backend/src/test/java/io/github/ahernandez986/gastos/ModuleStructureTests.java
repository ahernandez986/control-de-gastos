package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModuleStructureTests {

	@Test
	void hasTheEightModules() {
		ApplicationModules modules = ApplicationModules.of(ControlDeGastosApplication.class);

		assertThat(modules.stream().map(module -> module.getIdentifier().toString()))
			.containsExactlyInAnyOrder("auth", "cards", "ingestion", "transactions", "installments", "categories", "ai",
					"demo");
		modules.verify();
	}

	/** So that the login can start another application (docs/adr/0013-valores-propios-de-cada-app.md). */
	@Test
	void theLoginDependsOnNoOtherModule() {
		ApplicationModules modules = ApplicationModules.of(ControlDeGastosApplication.class);

		assertThat(modules.getModuleByName("auth").orElseThrow().getDirectDependencies(modules).stream()).isEmpty();
	}

}
