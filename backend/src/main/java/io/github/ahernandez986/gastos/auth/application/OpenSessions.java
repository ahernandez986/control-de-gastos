package io.github.ahernandez986.gastos.auth.application;

import java.util.UUID;

import io.github.ahernandez986.gastos.auth.CurrentSessions;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class OpenSessions implements CurrentSessions {

	private final UserSessions sessions;

	private final UserStore users;

	OpenSessions(UserSessions sessions, UserStore users) {
		this.sessions = sessions;
		this.users = users;
	}

	/** @throws SessionClosedException if the current session is not open */
	@Override
	@Transactional(readOnly = true)
	public void requireOpen(UUID userId, UUID sessionId) {
		sessions.list(userId, sessionId);
	}

	/**
	 * Mandatory, because a lock that ends before the write protects nothing.
	 * @throws SessionClosedException if the current session is not open
	 */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void requireOpenAndLockUser(UUID userId, UUID sessionId) {
		users.lock(userId);
		// After the lock, so it sees a deletion that has just finished.
		sessions.list(userId, sessionId);
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isDemo(UUID userId) {
		return users.findProfile(userId).orElseThrow(SessionClosedException::new).demo();
	}

}
