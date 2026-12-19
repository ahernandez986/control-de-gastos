package io.github.ahernandez986.archfixtures.webusesdatabase.alpha.adapter.web;

import org.springframework.jdbc.core.JdbcTemplate;

record Controller(JdbcTemplate jdbc) {
}
