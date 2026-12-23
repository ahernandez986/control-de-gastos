package io.github.ahernandez986.gastos.cards.adapter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import io.github.ahernandez986.gastos.cards.domain.BusinessCalendar;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

@Configuration(proxyBeanMethods = false)
class BusinessCalendarConfiguration {

	/** The application does not start with an invalid date in it. */
	@Bean
	BusinessCalendar businessCalendar() throws IOException {
		return BusinessCalendar
			.parse(new ClassPathResource("bank-holidays.txt").getContentAsString(StandardCharsets.UTF_8));
	}

}
