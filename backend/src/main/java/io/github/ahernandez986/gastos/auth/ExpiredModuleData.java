package io.github.ahernandez986.gastos.auth;

import java.time.Instant;

/** What another module deletes when its time comes. The purge asks it when the database is already awake (docs/adr/0009). */
public interface ExpiredModuleData {

	/**
	 * Runs in its own transaction, again while it reaches the maximum. It must not wait for the rows that
	 * another transaction is using.
	 * @return how many rows it deleted or changed, never more than the maximum
	 */
	int purge(Instant now, int maximum);

}
