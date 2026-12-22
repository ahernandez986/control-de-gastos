package io.github.ahernandez986.gastos.auth.adapter;

import java.util.stream.Stream;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.ErrorResponseException;

/** Every route needs an access token, except a closed list. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = Type.SERVLET)
class SecurityConfiguration {

	private static final String BEARER = "Bearer";

	/** Render checks the liveness route; if it asked for a token, no deployment would succeed. */
	private static final String[] PUBLIC_GET_ROUTES = { "/actuator/health", "/actuator/health/liveness",
			"/.well-known/jwks.json", GoogleLogin.START_PATH };

	private static final String[] PUBLIC_POST_ROUTES = { LoginExchangeController.PATH, RefreshController.PATH };

	@Bean
	SecurityFilterChain api(HttpSecurity http, AttemptLimits limits, BackgroundPurge purge) throws Exception {
		// ProblemErrorController writes the body. The reason of the rejection is not explained.
		AuthenticationEntryPoint unauthorized = (request, response, ex) -> {
			response.setHeader(HttpHeaders.WWW_AUTHENTICATE, BEARER);
			response.sendError(HttpStatus.UNAUTHORIZED.value());
		};
		AccessDeniedHandler forbidden = (request, response, ex) -> response.sendError(HttpStatus.FORBIDDEN.value());

		return stateless(http)
			.authorizeHttpRequests(requests -> requests.dispatcherTypeMatchers(DispatcherType.ERROR)
				.permitAll()
				.requestMatchers(HttpMethod.GET, PUBLIC_GET_ROUTES)
				.permitAll()
				.requestMatchers(HttpMethod.POST, PUBLIC_POST_ROUTES)
				.permitAll()
				.anyRequest()
				.authenticated())
			.oauth2ResourceServer(server -> server.jwt(Customizer.withDefaults())
				.bearerTokenResolver(tokensOutsidePublicRoutes())
				.authenticationEntryPoint(unauthorized)
				.accessDeniedHandler(forbidden))
			.exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized).accessDeniedHandler(forbidden))
			.addFilterBefore(new BodySizeFilter(matcher(HttpMethod.POST, PUBLIC_POST_ROUTES)),
					BearerTokenAuthenticationFilter.class)
			.addFilterAfter(new SessionLimitFilter(limits), AuthorizationFilter.class)
			.addFilterAfter(new PurgeFilter(purge), SessionLimitFilter.class)
			.build();
	}

	/** The same answer for a controller that rejects the token by itself. */
	static ErrorResponseException unauthorized() {
		ErrorResponseException unauthorized = new ErrorResponseException(HttpStatus.UNAUTHORIZED);
		unauthorized.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, BEARER);
		return unauthorized;
	}

	/** What every route shares, also the callback of Google. */
	static HttpSecurity stateless(HttpSecurity http) throws Exception {
		return http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			// Tokens travel in a header that browsers never send on their own. The only cookie is the one of
			// the login with Google, read only by its callback, which the state protects.
			.csrf(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable);
	}

	/** An app whose old token expired can still sign in, even if it sends that token. */
	private static BearerTokenResolver tokensOutsidePublicRoutes() {
		RequestMatcher publicRoutes = new OrRequestMatcher(matcher(HttpMethod.GET, PUBLIC_GET_ROUTES),
				matcher(HttpMethod.POST, PUBLIC_POST_ROUTES));
		BearerTokenResolver header = new DefaultBearerTokenResolver();
		return request -> publicRoutes.matches(request) ? null : header.resolve(request);
	}

	private static RequestMatcher matcher(HttpMethod method, String... routes) {
		PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
		return new OrRequestMatcher(
				Stream.of(routes).map(path -> paths.matcher(method, path)).toArray(RequestMatcher[]::new));
	}

}
