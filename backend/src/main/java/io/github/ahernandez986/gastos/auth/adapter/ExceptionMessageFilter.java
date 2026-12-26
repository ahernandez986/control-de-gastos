package io.github.ahernandez986.gastos.auth.adapter;

import java.io.IOException;

import io.github.ahernandez986.gastos.auth.application.ErrorReports;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.catalina.connector.ClientAbortException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Hides the messages of unexpected exceptions before Tomcat logs them, because they can contain
 * personal data. The log keeps their types and stack traces, and the owner receives an alert.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class ExceptionMessageFilter extends OncePerRequestFilter {

	private static final int MAX_CAUSES = 10;

	private final ErrorReports reports;

	ExceptionMessageFilter(ErrorReports reports) {
		this.reports = reports;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		try {
			chain.doFilter(request, response);
		}
		catch (Exception | Error ex) {
			if (!isClientGone(ex)) {
				reports.unexpected(ex);
			}
			throw withoutMessage(ex, MAX_CAUSES);
		}
	}

	/**
	 * A phone that loses its connection is not a failure. Only the errors of writing to it: the helper
	 * of Spring also accepts a lost connection with the database, which the owner must know about.
	 */
	private static boolean isClientGone(Throwable error) {
		Throwable cause = error;
		for (int i = 0; cause != null && i <= MAX_CAUSES; i++) {
			if (cause instanceof ClientAbortException || cause instanceof AsyncRequestNotUsableException) {
				return true;
			}
			cause = cause.getCause();
		}
		return false;
	}

	private static HiddenMessageException withoutMessage(Throwable original, int causesLeft) {
		Throwable cause = original.getCause();
		HiddenMessageException copy = new HiddenMessageException(original.getClass().getName(),
				cause == null || causesLeft == 0 ? null : withoutMessage(cause, causesLeft - 1));
		copy.setStackTrace(original.getStackTrace());
		return copy;
	}

	private static class HiddenMessageException extends RuntimeException {

		HiddenMessageException(String originalType, Throwable cause) {
			super(originalType, cause);
		}

	}

}
