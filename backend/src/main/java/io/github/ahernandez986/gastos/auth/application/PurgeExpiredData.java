package io.github.ahernandez986.gastos.auth.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.function.IntSupplier;

import io.github.ahernandez986.gastos.auth.ExpiredModuleData;
import io.github.ahernandez986.gastos.auth.UserDeletedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/** Deletes what expired, in small transactions (docs/adr/0009-purga-sin-sondeo.md). */
@Service
public class PurgeExpiredData {

	static final int BATCH = 100;

	/** What remains waits for the next purge. */
	static final int MAX_BATCHES = 10;

	private static final Logger log = LoggerFactory.getLogger(PurgeExpiredData.class);

	private final ExpiredData data;

	private final List<ExpiredModuleData> otherModules;

	private final TransactionOperations transaction;

	private final ApplicationEventPublisher events;

	private final Clock clock;

	private final ErrorReports reports;

	PurgeExpiredData(ExpiredData data, List<ExpiredModuleData> otherModules, TransactionOperations transaction,
			ApplicationEventPublisher events, Clock clock, ErrorReports reports) {
		this.data = data;
		this.otherModules = otherModules;
		this.transaction = transaction;
		this.events = events;
		this.clock = clock;
		this.reports = reports;
	}

	public void purgeAll() {
		for (ExpiredRows rows : ExpiredRows.values()) {
			purge(rows);
		}
		for (ExpiredModuleData module : otherModules) {
			purge(module.getClass().getSimpleName(), () -> module.purge(clock.instant(), BATCH));
		}
	}

	/** Never fails, so one kind of row does not stop the others. */
	public void purge(ExpiredRows rows) {
		purge(rows.name(), () -> deleteBatch(rows));
	}

	private void purge(String name, IntSupplier batch) {
		try {
			int deleted = BATCH;
			for (int i = 0; i < MAX_BATCHES && deleted == BATCH; i++) {
				deleted = transaction.execute(status -> batch.getAsInt());
			}
		}
		catch (RuntimeException ex) {
			// Without its message, which could hold personal data.
			log.warn("The purge of {} failed with {}", name, ex.getClass().getName());
			reports.unexpected(ex);
		}
	}

	/** The events belong to the transaction of the deletion. Unfinished users left nothing in other modules. */
	private int deleteBatch(ExpiredRows rows) {
		List<UUID> deleted = data.delete(rows, clock.instant().minus(rows.kept()), BATCH);
		if (rows == ExpiredRows.DEMO_USERS) {
			deleted.forEach(userId -> events.publishEvent(new UserDeletedEvent(userId)));
		}
		return deleted.size();
	}

}
