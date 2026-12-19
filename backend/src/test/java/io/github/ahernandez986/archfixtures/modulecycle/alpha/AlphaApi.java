package io.github.ahernandez986.archfixtures.modulecycle.alpha;

import io.github.ahernandez986.archfixtures.modulecycle.beta.BetaApi;

public record AlphaApi(BetaApi beta) {
}
