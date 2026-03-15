package com.streamdiff.connection;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/connections")
public class ConnectionController {

    private final ConnectionRegistry registry;

    public ConnectionController(ConnectionRegistry registry) {
        this.registry = registry;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<Map<String, Object>> create(@Valid @RequestBody ConnectionRequest req) {
        return registry.register(req)
                .map(e -> Map.of(
                        "name", e.name(),
                        "url", e.url(),
                        "status", e.status().name(),
                        "connectedAt", e.connectedAt().toString()
                ));
    }

    @GetMapping
    public Flux<Map<String, Object>> list() {
        return Flux.fromIterable(registry.list())
                .map(e -> Map.of(
                        "name", e.name(),
                        "url", e.url(),
                        "status", e.status().name(),
                        "connectedAt", e.connectedAt().toString()
                ));
    }

    @DeleteMapping("/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> remove(@PathVariable String name) {
        return registry.deregister(name);
    }
}
