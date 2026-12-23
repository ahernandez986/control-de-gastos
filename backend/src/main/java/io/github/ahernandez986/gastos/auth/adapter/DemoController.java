package io.github.ahernandez986.gastos.auth.adapter;

import io.github.ahernandez986.gastos.auth.adapter.LoginExchangeController.Tokens;
import io.github.ahernandez986.gastos.auth.application.DemosFullException;
import io.github.ahernandez986.gastos.auth.application.StartDemo;
import io.github.ahernandez986.gastos.auth.domain.DeviceName;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** The only way in without Google, so it also works with that login turned off. */
@RestController
class DemoController {

	static final String PATH = "/api/v1/auth/demo";

	private final StartDemo startDemo;

	private final AttemptLimits limits;

	DemoController(StartDemo startDemo, AttemptLimits limits) {
		this.startDemo = startDemo;
		this.limits = limits;
	}

	record DemoRequest(String deviceName) {
	}

	@PostMapping(PATH)
	ResponseEntity<Tokens> start(@RequestBody DemoRequest body, HttpServletRequest request) {
		DeviceName device;
		try {
			device = new DeviceName(body.deviceName());
		}
		catch (IllegalArgumentException ex) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
		}
		limits.count(PublicRoute.DEMO, request);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Tokens.of(startDemo.start(device)));
	}

	@ExceptionHandler
	ErrorResponseException full(DemosFullException ex) {
		ErrorResponseException rejection = new ErrorResponseException(HttpStatus.SERVICE_UNAVAILABLE);
		rejection.getHeaders().set(HttpHeaders.RETRY_AFTER, AttemptLimitsConfiguration.retryAfter(ex.retryAfter()));
		return rejection;
	}

}
