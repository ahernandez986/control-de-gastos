package io.github.ahernandez986.gastos.auth.application;

/** Tells the owner about errors that nobody expected (docs/adr/0015-monitoreo-de-errores.md). */
public interface ErrorReports {

	/**
	 * Only the types of the error and of its causes, and where they happened, leave the application.
	 * It never fails and never waits for the network.
	 */
	void unexpected(Throwable error);

}
