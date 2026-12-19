package io.github.ahernandez986.archfixtures.valid.alpha.application;

import org.springframework.stereotype.Service;
import io.github.ahernandez986.archfixtures.valid.alpha.AlphaApi;

@Service
class TotalService implements AlphaApi {

	private final AmountStore store;

	TotalService(AmountStore store) {
		this.store = store;
	}

	@Override
	public long total() {
		return store.load().cents();
	}

}
