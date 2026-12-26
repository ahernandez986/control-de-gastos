package io.github.ahernandez986.gastos.auth.adapter;

import com.github.benmanes.caffeine.cache.Ticker;
import io.github.ahernandez986.gastos.auth.application.ErrorReports;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;

/** Without SENTRY_DSN, which is how it runs everywhere except in production, nothing is sent. */
@Configuration(proxyBeanMethods = false)
class ErrorReportsConfiguration {

	private static final Logger LOG = LoggerFactory.getLogger(ErrorReportsConfiguration.class);

	private static final int SHORT_COMMIT = 7;

	@Bean
	ErrorReports errorReports(@Value("${errors.sentry-dsn}") String dsn,
			@Value("${spring.application.version:unknown}") String version, @Value("${errors.commit}") String commit,
			@Value("${auth.behind-render}") boolean onRender, Ticker ticker) {
		if (dsn.isBlank()) {
			return error -> {
			};
		}
		return new SentryErrorReports(dsn.strip(), release(version, commit), onRender ? "production" : "local", ticker);
	}

	/** With the commit, because several deployments share one version. */
	static String release(String version, String commit) {
		return commit.isBlank() ? version : version + "+" + commit.substring(0, Math.min(SHORT_COMMIT, commit.length()));
	}

	/** To check in production that the alert arrives, without a route that causes errors. */
	@Bean
	ApplicationListener<ApplicationReadyEvent> testAlert(@Value("${errors.test-alert}") boolean enabled,
			ErrorReports reports) {
		return ready -> {
			if (enabled) {
				reports.unexpected(new TestAlertException());
			}
		};
	}

	/** The listeners of events between modules run in another thread, where no request sees their errors. */
	@Bean
	AsyncConfigurer reportsErrorsOfListeners(ErrorReports reports) {
		return new AsyncConfigurer() {
			@Override
			public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
				return (error, method, parameters) -> {
					// Without the message, which could hold personal data.
					LOG.error("{}.{} failed with {}", method.getDeclaringClass().getSimpleName(), method.getName(),
							error.getClass().getName());
					reports.unexpected(error);
				};
			}
		};
	}

	static class TestAlertException extends RuntimeException {

	}

}
