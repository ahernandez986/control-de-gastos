package io.github.ahernandez986.gastos.auth.adapter;

import java.io.IOException;
import java.nio.ByteBuffer;

import io.github.ahernandez986.gastos.auth.CaptureTokens;
import io.github.ahernandez986.gastos.auth.application.CaptureTokenFormat;
import io.github.ahernandez986.gastos.auth.application.Secrets;
import io.github.ahernandez986.gastos.auth.application.TooManyAttemptsException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * The only route of the capture token. It checks the format and the attempts before anything uses the
 * database, and leaves the token for the controller, which finds its user in the transaction of the write.
 */
class CaptureFilter extends OncePerRequestFilter {

	static final String PATH = "/api/v1/ingestions";

	private final RequestMatcher route;

	private final CaptureTokenFormat format;

	private final Secrets secrets;

	private final AttemptLimits limits;

	private final BackgroundPurge purge;

	private final DefaultBearerTokenResolver header = new DefaultBearerTokenResolver();

	CaptureFilter(RequestMatcher route, CaptureTokenFormat format, Secrets secrets, AttemptLimits limits,
			BackgroundPurge purge) {
		this.route = route;
		this.format = format;
		this.secrets = secrets;
		this.limits = limits;
		this.purge = purge;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !route.matches(request);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String token = token(request);
		if (!format.matches(token)) {
			// ProblemErrorController writes the body.
			response.setHeader(HttpHeaders.WWW_AUTHENTICATE, SecurityConfiguration.BEARER);
			response.sendError(HttpStatus.UNAUTHORIZED.value());
			return;
		}
		try {
			limits.count(PublicRoute.CAPTURE, request);
			limits.countCapture(ByteBuffer.wrap(secrets.hash(token)));
		}
		catch (TooManyAttemptsException ex) {
			response.setHeader(HttpHeaders.RETRY_AFTER, AttemptLimitsConfiguration.retryAfter(ex.retryAfter()));
			response.sendError(HttpStatus.TOO_MANY_REQUESTS.value());
			return;
		}
		request.setAttribute(CaptureTokens.REQUEST_ATTRIBUTE, token);
		chain.doFilter(request, response);
		if (response.getStatus() == HttpStatus.OK.value()) {
			// The token worked. Someone who only captures never sends an access token.
			purge.authenticatedRequest();
		}
	}

	/** Null if there is none that can be read. */
	private String token(HttpServletRequest request) {
		try {
			return header.resolve(request);
		}
		catch (OAuth2AuthenticationException ex) {
			return null;
		}
	}

}
