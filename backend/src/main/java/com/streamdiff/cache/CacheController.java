package com.streamdiff.cache;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
@RequestMapping("/api/connections/{name}/keys")
public class CacheController {

    private final CacheInspector inspector;

    public CacheController(CacheInspector inspector) {
        this.inspector = inspector;
    }

    @GetMapping
    public Flux<KeyEntry> scanKeys(
            @PathVariable String name,
            @RequestParam(defaultValue = "*") String pattern,
            @RequestParam(defaultValue = "200") int limit) {
        return inspector.scanKeys(name, pattern).take(limit);
    }

    @GetMapping("/{key}")
    public Mono<KeyValue> getKey(
            @PathVariable String name,
            @PathVariable String key) {
        return inspector.getKey(name, key);
    }

    @PutMapping("/{key}")
    public Mono<Map<String, String>> setKey(
            @PathVariable String name,
            @PathVariable String key,
            @RequestBody KeyUpdateRequest req) {
        return inspector.setKey(name, key, req)
                .thenReturn(Map.of("status", "updated"));
    }

    @DeleteMapping("/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> deleteKey(
            @PathVariable String name,
            @PathVariable String key) {
        return inspector.deleteKey(name, key).then();
    }
}
