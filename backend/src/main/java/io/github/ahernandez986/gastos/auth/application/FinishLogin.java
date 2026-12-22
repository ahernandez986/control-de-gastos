package io.github.ahernandez986.gastos.auth.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import io.github.ahernandez986.gastos.auth.application.LoginCodeStore.NewLoginCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Turns a login completed with Google into a one-time code for the app. */
@Service
public class FinishLogin {

	static final Duration CODE_LIFETIME = Duration.ofSeconds(60);

	private final UserStore users;

	private final LoginCodeStore codes;

	private final Secrets secrets;

	private final Clock clock;

	FinishLogin(UserStore users, LoginCodeStore codes, Secrets secrets, Clock clock) {
		this.users = users;
		this.codes = codes;
		this.secrets = secrets;
		this.clock = clock;
	}

	/**
	 * The version of the privacy notice waits with the code. Only the exchange may record it as
	 * accepted, because it proves that the login comes back to whoever started it.
	 */
	@Transactional
	public String finish(GoogleAccount account, String codeChallenge, String redirectUri,
			String privacyNoticeVersion) {
		Instant now = clock.instant();
		UUID userId = users.findOrCreate(account, now);
		String code = secrets.random();
		codes.save(new NewLoginCode(userId, secrets.hash(code), codeChallenge, redirectUri, privacyNoticeVersion,
				now.plus(CODE_LIFETIME)));
		return code;
	}

}
