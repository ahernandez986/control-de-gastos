package io.github.ahernandez986.gastos.auth.application;

import java.time.Instant;

/** Where the purge deletes. */
public interface ExpiredData {

	/**
	 * Deletes the rows whose date is not after the limit, without waiting for those that another
	 * transaction is using. Needs a transaction.
	 * @return how many it deleted, never more than the maximum
	 */
	int delete(ExpiredRows rows, Instant limit, int maximum);

}
