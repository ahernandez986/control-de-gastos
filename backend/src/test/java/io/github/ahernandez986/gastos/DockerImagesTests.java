package io.github.ahernandez986.gastos;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/** The image trains its AOT cache against a database; it must be the same PostgreSQL as everywhere else. */
class DockerImagesTests {

	private static final Path DOCKERFILE = Path.of(System.getProperty("basedir", ".")).resolve("Dockerfile");

	@Test
	void dockerfileTrainsWithTheComposePostgresImage() throws IOException {
		assertThat(Files.readString(DOCKERFILE).lines())
			.contains("FROM " + PostgresImage.REFERENCE + " AS train");
	}

}
