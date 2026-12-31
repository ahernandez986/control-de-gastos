package io.github.ahernandez986.gastos.auth;

/** Tells the owner about an error that a module caught, because the request could still answer. */
public interface UnexpectedErrors {

	/** Its message never leaves the application. It never fails and never waits for the network. */
	void report(Throwable error);

}
