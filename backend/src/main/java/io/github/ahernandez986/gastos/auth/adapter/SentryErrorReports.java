package io.github.ahernandez986.gastos.auth.adapter;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import io.github.ahernandez986.gastos.auth.application.ErrorReports;
import io.sentry.Sentry;
import io.sentry.SentryEvent;
import io.sentry.SentryLevel;
import io.sentry.SentryOptions;
import io.sentry.protocol.SdkVersion;
import io.sentry.protocol.SentryException;
import io.sentry.protocol.SentryStackFrame;
import io.sentry.protocol.SentryStackTrace;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends errors to Sentry without anything personal. The library never sees the exception: each event
 * is built here with a closed list of fields, and whatever the library adds is dropped before sending.
 */
class SentryErrorReports implements ErrorReports, AutoCloseable {

	private static final Logger LOG = LoggerFactory.getLogger(SentryErrorReports.class);

	private static final String OWN_CODE = "io.github.ahernandez986.gastos";

	private static final int MAX_CAUSES = 10;

	private static final int MAX_FRAMES = 100;

	/** The same error is sent once in this time, so that repeating it cannot use up the free quota. */
	static final Duration PAUSE = Duration.ofHours(1);

	/** By place, a mark of the report that was sent. */
	private final Cache<String, Object> sent;

	SentryErrorReports(String dsn, String release, String environment, Ticker ticker) {
		this.sent = Caffeine.newBuilder().ticker(ticker).expireAfterWrite(PAUSE).maximumSize(1_000).build();
		try {
			Sentry.init(options(dsn, release, environment));
		}
		catch (RuntimeException ex) {
			// Without the cause, whose message repeats the value.
			throw new IllegalStateException("SENTRY_DSN is not a valid address of a Sentry project");
		}
	}

	private static SentryOptions options(String dsn, String release, String environment) {
		SentryOptions options = new SentryOptions();
		options.setDsn(dsn);
		options.setRelease(release);
		options.setEnvironment(environment);
		options.setBeforeSend((event, hint) -> onlyAllowed(event));
		options.setSendDefaultPii(false);
		options.setAttachServerName(false);
		options.setAttachStacktrace(false);
		options.setAttachThreads(false);
		options.setSendModules(false);
		options.setMaxBreadcrumbs(0);
		options.setSendClientReports(false);
		options.setEnableAutoSessionTracking(false);
		// Both would send errors, or stop the library, without going through this class.
		options.setEnableUncaughtExceptionHandler(false);
		options.setEnableShutdownHook(false);
		return options;
	}

	@Override
	public void unexpected(Throwable error) {
		try {
			List<Throwable> chain = chain(error);
			// Only the first report of the hour finds its own mark.
			Object mark = new Object();
			if (sent.get(place(chain), place -> mark) == mark) {
				SentryEvent event = new SentryEvent();
				event.setLevel(SentryLevel.ERROR);
				// Sentry reads the causes first.
				event.setExceptions(chain.reversed().stream().map(SentryErrorReports::withoutMessage).toList());
				Sentry.captureEvent(event);
			}
		}
		catch (RuntimeException ex) {
			LOG.warn("An error could not be reported: {}", ex.getClass().getName());
		}
	}

	private static List<Throwable> chain(Throwable error) {
		List<Throwable> chain = new ArrayList<>();
		for (Throwable next = error; next != null && chain.size() <= MAX_CAUSES; next = next.getCause()) {
			chain.add(next);
		}
		return chain;
	}

	/** The types and, for each one, the first line of this application, or of any other without one. */
	private static String place(List<Throwable> chain) {
		StringBuilder place = new StringBuilder();
		for (Throwable error : chain) {
			StackTraceElement[] trace = error.getStackTrace();
			StackTraceElement first = trace.length == 0 ? null : trace[0];
			for (StackTraceElement line : trace) {
				if (line.getClassName().startsWith(OWN_CODE)) {
					first = line;
					break;
				}
			}
			place.append(error.getClass().getName()).append('@');
			if (first != null) {
				place.append(first.getClassName()).append(':').append(first.getLineNumber());
			}
			place.append('\n');
		}
		return place.toString();
	}

	private static SentryException withoutMessage(Throwable error) {
		List<SentryStackFrame> frames = new ArrayList<>();
		for (StackTraceElement line : error.getStackTrace()) {
			if (frames.size() == MAX_FRAMES) {
				break;
			}
			SentryStackFrame frame = new SentryStackFrame();
			frame.setModule(line.getClassName());
			frame.setFunction(line.getMethodName());
			frame.setFilename(line.getFileName());
			if (line.getLineNumber() > 0) {
				frame.setLineno(line.getLineNumber());
			}
			frame.setInApp(line.getClassName().startsWith(OWN_CODE));
			frames.add(frame);
		}
		SentryException exception = new SentryException();
		exception.setType(error.getClass().getName());
		// Sentry reads the oldest call first.
		exception.setStacktrace(new SentryStackTrace(frames.reversed()));
		return exception;
	}

	/** A new event, so that a field added by a future version of the library does not leave either. */
	private static SentryEvent onlyAllowed(SentryEvent event) {
		SentryEvent allowed = new SentryEvent(event.getTimestamp());
		allowed.setEventId(event.getEventId());
		allowed.setLevel(event.getLevel());
		allowed.setPlatform("java");
		allowed.setExceptions(event.getExceptions());
		allowed.setRelease(event.getRelease());
		allowed.setEnvironment(event.getEnvironment());
		SdkVersion library = event.getSdk();
		if (library != null) {
			allowed.setSdk(new SdkVersion(library.getName(), library.getVersion()));
		}
		return allowed;
	}

	/** Sends what still waits, for a short time. */
	@Override
	public void close() {
		Sentry.close();
	}

}
