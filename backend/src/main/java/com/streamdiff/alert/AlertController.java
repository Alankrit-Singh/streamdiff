package com.streamdiff.alert;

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
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
@RequestMapping("/api/connections/{name}/alerts")
public class AlertController {

    private final AlertDispatcher dispatcher;

    public AlertController(AlertDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<Map<String, String>> configure(
            @PathVariable String name,
            @Valid @RequestBody AlertConfig config) {
        dispatcher.configure(name, new AlertConfig(
                name,
                config.lagThreshold(),
                config.stuckThreshold(),
                config.webhookUrl()
        ));
        return Mono.just(Map.of("status", "configured", "connection", name));
    }

    @GetMapping
    public Mono<AlertConfig> getConfig(@PathVariable String name) {
        AlertConfig config = dispatcher.getConfig(name);
        if (config == null) {
            return Mono.error(new IllegalArgumentException("No alert config for: " + name));
        }
        return Mono.just(config);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> removeConfig(@PathVariable String name) {
        dispatcher.removeConfig(name);
        return Mono.empty();
    }
}
