package io.github.ahernandez986.gastos.auth.adapter;

import java.time.Clock;

import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import io.github.ahernandez986.gastos.auth.application.AccessTokenSigner;
import io.github.ahernandez986.gastos.auth.application.RecentRevocations;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Keys, signature and validation of access tokens (docs/adr/0005-llaves-es256-y-rotacion.md). */
@Configuration(proxyBeanMethods = false)
class AccessTokenConfiguration {

	/** The only clock of the module, so that tests can move it. */
	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

	@Bean
	SigningKeys signingKeys(@Value("${auth.signing-keys}") String configured,
			@Value("${auth.temporary-key-allowed}") boolean temporaryAllowed) {
		if (!configured.isBlank()) {
			return SigningKeys.parse(configured);
		}
		if (!temporaryAllowed) {
			throw new IllegalStateException("AUTH_SIGNING_KEYS is missing. See Deployment in CONTRIBUTING.md");
		}
		LoggerFactory.getLogger(AccessTokenConfiguration.class)
			.warn("Access tokens are signed with a temporary key and stop working when the application stops");
		return SigningKeys.temporary();
	}

	@Bean
	AccessTokenSigner accessTokenSigner(SigningKeys keys) {
		return new JwtAccessTokenSigner(keys);
	}

	@Bean
	RecentRevocations recentRevocations(Clock clock) {
		return new RecentRevocations(clock);
	}

	@Bean
	JwtDecoder accessTokenDecoder(SigningKeys keys, Clock clock, RecentRevocations revocations) {
		return decoder(keys, clock, revocations);
	}

	/** The kid only chooses between the configured keys; a key inside the token is ignored. */
	static JwtDecoder decoder(SigningKeys keys, Clock clock, RecentRevocations revocations) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSource(new ImmutableJWKSet<>(keys.verification()))
			.jwsAlgorithm(SignatureAlgorithm.ES256)
			.build();
		decoder.setJwtValidator(new AccessTokenValidator(clock, revocations));
		return decoder;
	}

}
