package io.github.ahernandez986.archfixtures.applicationusesweb.alpha.application;

import org.springframework.http.ResponseEntity;

record UseCase(ResponseEntity<String> response) {
}
