package com.streamdiff.stream;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/connections/{name}/streams")
public class StreamController {

    private final StreamExplorer explorer;

    public StreamController(StreamExplorer explorer) {
        this.explorer = explorer;
    }

    @GetMapping
    public Flux<StreamSummary> listStreams(
            @PathVariable String name,
            @RequestParam(defaultValue = "200") int limit) {
        return explorer.listStreams(name, Math.min(limit, 1000));
    }

    @GetMapping("/{stream}/groups")
    public Mono<List<GroupInfo>> listGroups(
            @PathVariable String name,
            @PathVariable String stream) {
        return explorer.listGroups(name, stream);
    }

    @GetMapping("/{stream}/messages")
    public Flux<MessageEntry> browseMessages(
            @PathVariable String name,
            @PathVariable String stream,
            @RequestParam(defaultValue = "-") String from,
            @RequestParam(defaultValue = "+") String to,
            @RequestParam(defaultValue = "100") int count) {
        return explorer.browseMessages(name, stream, from, to, Math.min(count, 1000));
    }

    @GetMapping("/{stream}/pending")
    public Flux<PendingEntry> listPending(
            @PathVariable String name,
            @PathVariable String stream,
            @RequestParam String group,
            @RequestParam(defaultValue = "100") int count) {
        return explorer.listPending(name, stream, group, Math.min(count, 1000));
    }

    @PostMapping("/{stream}/ack")
    public Mono<Map<String, Long>> ack(
            @PathVariable String name,
            @PathVariable String stream,
            @Valid @RequestBody AckRequest req) {
        return explorer.ack(name, stream, req.group(), req.ids())
                .map(acknowledged -> Map.of("acknowledged", acknowledged));
    }
}
