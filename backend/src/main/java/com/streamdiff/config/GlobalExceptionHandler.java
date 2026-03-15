package com.streamdiff.config;

import com.streamdiff.connection.NoSuchConnectionException;
import io.lettuce.core.RedisCommandExecutionException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(NoSuchConnectionException.class)
    public Mono<ResponseEntity<Map<String, String>>> handleNoConnection(NoSuchConnectionException ex) {
        return Mono.just(ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", "connection_not_found", "name", ex.getName())));
    }

    @ExceptionHandler(RedisCommandExecutionException.class)
    public Mono<ResponseEntity<Map<String, String>>> handleRedisError(RedisCommandExecutionException ex) {
        return Mono.just(ResponseEntity
                .status(HttpStatus.BAD_GATEWAY)
                .body(Map.of("error", "redis_error", "message", ex.getMessage())));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public Mono<ResponseEntity<Map<String, String>>> handleBadArgs(IllegalArgumentException ex) {
        return Mono.just(ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "bad_request", "message", ex.getMessage())));
    }
}
