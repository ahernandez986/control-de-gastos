package io.github.ahernandez986.gastos.auth.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.EOFException;
import java.io.IOException;
import java.net.SocketException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import jakarta.servlet.ServletException;
import org.apache.catalina.connector.ClientAbortException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

class ExceptionMessageFilterTests {

	private final List<Throwable> reported = new ArrayList<>();

	static Stream<Exception> failures() {
		return Stream.of(new IllegalStateException("private-text"),
				// The database closes the connection, which is not a phone that left.
				new CannotCreateTransactionException("private-text",
						new SQLException("private-text", new SocketException("Connection reset"))),
				new ServletException("private-text", new EOFException("private-text")));
	}

	@ParameterizedTest
	@MethodSource("failures")
	void aFailureIsReported(Exception error) {
		run(error);

		assertThat(reported).containsExactly(error);
	}

	static Stream<Exception> phonesThatLeft() {
		return Stream.of(new ClientAbortException(new IOException("Broken pipe")),
				new ServletException(new AsyncRequestNotUsableException("private-text")));
	}

	@ParameterizedTest
	@MethodSource("phonesThatLeft")
	void aPhoneThatLeftIsNot(Exception error) {
		run(error);

		assertThat(reported).isEmpty();
	}

	@Test
	@Timeout(5)
	void anErrorThatCausesItselfEnds() {
		Exception first = new IllegalStateException("private-text");
		first.initCause(new IllegalArgumentException("private-text", first));

		run(first);

		assertThat(reported).containsExactly(first);
	}

	private void run(Exception error) {
		assertThatThrownBy(() -> new ExceptionMessageFilter(reported::add).doFilter(new MockHttpServletRequest(),
				new MockHttpServletResponse(), (request, response) -> {
					if (error instanceof IOException io) {
						throw io;
					}
					if (error instanceof ServletException servlet) {
						throw servlet;
					}
					throw (RuntimeException) error;
				}))
			.hasMessage(error.getClass().getName())
			.hasMessageNotContaining("private-text");
	}

}
