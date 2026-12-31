package io.github.ahernandez986.gastos.auth.application;

import io.github.ahernandez986.gastos.auth.UnexpectedErrors;
import org.springframework.stereotype.Component;

@Component
class ErrorsOfOtherModules implements UnexpectedErrors {

	private final ErrorReports reports;

	ErrorsOfOtherModules(ErrorReports reports) {
		this.reports = reports;
	}

	@Override
	public void report(Throwable error) {
		reports.unexpected(error);
	}

}
