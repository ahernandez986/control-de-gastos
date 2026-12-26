package io.github.ahernandez986.gastos.auth.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.nio.file.Files;
import java.nio.file.Path;

import com.github.benmanes.caffeine.cache.Ticker;
import io.github.ahernandez986.gastos.auth.application.ErrorReports;
import io.sentry.Sentry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ErrorReportsSettingsTests {

	@ParameterizedTest
	@ValueSource(strings = { "", " " })
	void withoutAnAddressNothingIsSent(String dsn) {
		ErrorReports reports = reports(dsn);

		reports.unexpected(new IllegalStateException());

		assertThat(reports).isNotInstanceOf(SentryErrorReports.class);
		assertThat(Sentry.isEnabled()).isFalse();
	}

	/** Local runs, tests and CI have none. */
	@Test
	void onlyAVariableTurnsItOn() throws Exception {
		assertThat(Files.readString(Path.of("src/main/resources/application.yml"))).contains("sentry-dsn: ${SENTRY_DSN:}",
				"test-alert: ${SENTRY_TEST_ALERT:false}");
	}

	@ParameterizedTest
	@ValueSource(strings = { "private-text", "https://example.com/private-text", "https://private-text@example.com" })
	void aWrongAddressDoesNotStartAndIsNotRepeated(String dsn) {
		assertThatIllegalStateException().isThrownBy(() -> reports(dsn))
			.withMessageContaining("SENTRY_DSN")
			.withMessageNotContaining("private-text")
			.withNoCause();
	}

	@ParameterizedTest
	@CsvSource({ "1.2.3, 0123456789abcdef, 1.2.3+0123456", "1.2.3, '', 1.2.3", "1.2.3, 0123, 1.2.3+0123" })
	void theReleaseSaysTheVersionAndTheCommit(String version, String commit, String release) {
		assertThat(ErrorReportsConfiguration.release(version, commit)).isEqualTo(release);
	}

	private static ErrorReports reports(String dsn) {
		return new ErrorReportsConfiguration().errorReports(dsn, "1.2.3", "", false, Ticker.systemTicker());
	}

}
