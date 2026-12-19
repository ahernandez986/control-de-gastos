package io.github.ahernandez986.gastos.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.lang.ArchRule;

/**
 * Hexagonal rules for every module under a root package.
 *
 * <pre>
 * module                      public API for other modules
 * module.domain               business rules in plain Java
 * module.application          use cases and ports
 * module.adapter              web, messaging and other technology
 * module.adapter.persistence  the only place with database access
 * </pre>
 *
 * Spring Modulith checks the boundaries between modules.
 */
enum ArchitectureRules {

	DOMAIN_IS_PLAIN_JAVA {
		@Override
		ArchRule in(String root) {
			return classes().that()
				.resideInAPackage(root + ".*.domain..")
				.should()
				.onlyDependOnClassesThat(resideInAPackage(root + ".*.domain..")
					.or(resideInAPackage("java..").and(not(resideInAnyPackage("java.sql..", "java.net..")))));
		}
	},

	CORE_DOES_NOT_USE_ADAPTERS {
		@Override
		ArchRule in(String root) {
			return noClasses().that()
				.resideInAnyPackage(root + ".*", root + ".*.application..")
				.should()
				.dependOnClassesThat()
				.resideInAnyPackage(root + ".*.adapter..", "org.springframework.web..", "org.springframework.http..",
						"jakarta.servlet..");
		}
	},

	DATABASE_ACCESS_ONLY_IN_PERSISTENCE_ADAPTERS {
		@Override
		ArchRule in(String root) {
			return noClasses().that()
				.resideInAPackage(root + "..")
				.and()
				.resideOutsideOfPackage(root + ".*.adapter.persistence..")
				.should()
				.dependOnClassesThat()
				.resideInAnyPackage("java.sql..", "javax.sql..", "jakarta.persistence..", "org.hibernate..",
						"org.springframework.data..", "org.springframework.jdbc..", "org.springframework.orm..");
		}
	},

	CLASSES_LIVE_IN_A_KNOWN_LAYER {
		@Override
		ArchRule in(String root) {
			return classes().that()
				.resideInAPackage(root + ".*..")
				.should()
				.resideInAnyPackage(root + ".*", root + ".*.domain..", root + ".*.application..",
						root + ".*.adapter..");
		}
	};

	/** The rule for the modules under the root package. Modules may still be empty. */
	abstract ArchRule in(String root);

	ArchRule forModulesOf(String root) {
		return in(root).allowEmptyShould(true).as(name());
	}

}
