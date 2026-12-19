package io.github.ahernandez986.archfixtures.valid.alpha.adapter.persistence;

import org.springframework.jdbc.core.JdbcTemplate;
import io.github.ahernandez986.archfixtures.valid.alpha.application.AmountStore;
import io.github.ahernandez986.archfixtures.valid.alpha.domain.Amount;

record JdbcAmountStore(JdbcTemplate jdbc) implements AmountStore {

	@Override
	public Amount load() {
		return new Amount(jdbc.queryForObject("SELECT 1", Long.class));
	}

}
