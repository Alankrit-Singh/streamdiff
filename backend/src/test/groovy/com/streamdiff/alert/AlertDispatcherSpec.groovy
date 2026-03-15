package com.streamdiff.alert

import com.streamdiff.health.HealthSample
import org.springframework.web.reactive.function.client.WebClient
import spock.lang.Specification
import spock.lang.Subject

import java.time.Duration
import java.time.Instant

class AlertDispatcherSpec extends Specification {

    WebClient mockWebClient = Mock(WebClient)

    @Subject
    AlertDispatcher dispatcher = new AlertDispatcher(mockWebClient)

    def "evaluate() does nothing when no alert config is set for the connection"() {
        given:
        def sample = healthSample("prod", 999L, false)

        when:
        dispatcher.evaluate(sample)

        then:
        0 * mockWebClient._
    }

    def "evaluate() does not fire when lag is below threshold"() {
        given:
        dispatcher.configure("prod", new AlertConfig("prod", 1000L,
                Duration.ofMinutes(5), "https://hooks.example.com"))
        def sample = healthSample("prod", 500L, false)

        when:
        dispatcher.evaluate(sample)

        then:
        0 * mockWebClient._
    }

    def "configure() then getConfig() returns the saved config"() {
        given:
        def config = new AlertConfig("prod", 500L, Duration.ofMinutes(5),
                "https://hooks.slack.com/test")

        when:
        dispatcher.configure("prod", config)

        then:
        dispatcher.getConfig("prod") == config
    }

    def "removeConfig() deletes the alert config"() {
        given:
        dispatcher.configure("prod",
                new AlertConfig("prod", 100L, Duration.ofMinutes(5), "https://x.com"))

        when:
        dispatcher.removeConfig("prod")

        then:
        dispatcher.getConfig("prod") == null
    }

    // ── Helpers ─────────────────────────────────────────────────────────

    private static HealthSample healthSample(String conn, long lag, boolean stuck) {
        new HealthSample(conn, "test-stream", "test-group",
                lag, 0L, 1L, stuck, 0.0, Instant.now())
    }
}
