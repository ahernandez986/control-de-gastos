package io.github.ahernandez986.gastos.auth.adapter;

import java.util.List;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import io.github.ahernandez986.gastos.auth.application.AccessTokenSigner;
import io.github.ahernandez986.gastos.auth.domain.AccessTokenClaims;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class JwtAccessTokenSigner implements AccessTokenSigner {

	/** Fixed names: each environment is told apart by its own key. */
	static final String ISSUER = "control-de-gastos";

	static final String AUDIENCE = "control-de-gastos-api";

	private final JwtEncoder encoder;

	private final JwsHeader header;

	JwtAccessTokenSigner(SigningKeys keys) {
		this.encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(keys.active())));
		this.header = JwsHeader.with(SignatureAlgorithm.ES256).keyId(keys.active().getKeyID()).build();
	}

	@Override
	public String sign(AccessTokenClaims claims) {
		JwtClaimsSet.Builder set = JwtClaimsSet.builder()
			.issuer(ISSUER)
			.audience(List.of(AUDIENCE))
			.subject(claims.userId().toString())
			.claim("sid", claims.sessionId().toString())
			.claim("demo", claims.demo())
			.issuedAt(claims.issuedAt())
			.notBefore(claims.issuedAt())
			.expiresAt(claims.expiresAt());
		if (claims.privacyNoticeVersion() != null) {
			set.claim("pv", claims.privacyNoticeVersion());
		}
		return encoder.encode(JwtEncoderParameters.from(header, set.build())).getTokenValue();
	}

}
