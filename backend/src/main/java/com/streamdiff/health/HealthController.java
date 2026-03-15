package com.streamdiff.health;

import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api/connections/{name}/health")
public class HealthController {

    private final SampleBroadcaster broadcaster;
    private final HealthSampler     sampler;

    public HealthController(SampleBroadcaster broadcaster, HealthSampler sampler) {
        this.broadcaster = broadcaster;
        this.sampler     = sampler;
    }

    /**
     * SSE endpoint — streams a HealthSample event on every sampler tick.
     * Calling this also starts sampling for the connection (idempotent).
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<HealthSample>> healthStream(@PathVariable String name) {
        sampler.startSampling(name);

        return broadcaster.streamFor(name)
                .map(sample -> ServerSentEvent.<HealthSample>builder()
                        .id(sample.sampledAt().toString())
                        .event("health")
                        .data(sample)
                        .build());
    }
}
