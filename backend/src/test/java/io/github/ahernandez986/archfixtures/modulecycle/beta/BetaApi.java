package io.github.ahernandez986.archfixtures.modulecycle.beta;

import io.github.ahernandez986.archfixtures.modulecycle.alpha.AlphaApi;

public record BetaApi(AlphaApi alpha) {
}
