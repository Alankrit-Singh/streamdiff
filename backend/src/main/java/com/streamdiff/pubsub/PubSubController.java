package com.streamdiff.pubsub;

import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
@RequestMapping("/api/connections/{name}/pubsub")
public class PubSubController {

    private final PubSubMonitor monitor;

    public PubSubController(PubSubMonitor monitor) {
        this.monitor = monitor;
    }

    @GetMapping(value = "/subscribe", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<PubSubMessage>> subscribe(
            @PathVariable String name,
            @RequestParam String channel) {
        return monitor.subscribe(name, channel)
                .map(msg -> ServerSentEvent.<PubSubMessage>builder()
                        .event("message")
                        .data(msg)
                        .build());
    }

    @GetMapping(value = "/psubscribe", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<PubSubMessage>> psubscribe(
            @PathVariable String name,
            @RequestParam String pattern) {
        return monitor.psubscribe(name, pattern)
                .map(msg -> ServerSentEvent.<PubSubMessage>builder()
                        .event("message")
                        .data(msg)
                        .build());
    }

    @PostMapping("/publish")
    public Mono<Map<String, Long>> publish(
            @PathVariable String name,
            @Valid @RequestBody PublishRequest req) {
        return monitor.publish(name, req.channel(), req.message())
                .map(receivers -> Map.of("receivers", receivers));
    }
}
