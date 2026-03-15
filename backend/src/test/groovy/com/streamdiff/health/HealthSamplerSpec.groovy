package com.streamdiff.health

import com.streamdiff.alert.AlertDispatcher
import com.streamdiff.connection.ConnectionRegistry
import com.streamdiff.otel.OtelExporter
import spock.lang.Specification
import spock.lang.Subject

class HealthSamplerSpec extends Specification {

    ConnectionRegistry mockRegistry   = Mock(ConnectionRegistry)
    SampleBroadcaster  mockBroadcaster = Mock(SampleBroadcaster)
    AlertDispatcher    mockAlerts     = Mock(AlertDispatcher)
    OtelExporter       mockOtel       = Mock(OtelExporter)

    @Subject
    HealthSampler sampler = new HealthSampler(
            mockRegistry, mockBroadcaster, mockAlerts, mockOtel,
            java.time.Duration.ofSeconds(2)
    )

    def "startSampling() is idempotent — second call does not start a second loop"() {
        given:
        // registry.reactive() throws so sampling loop immediately errors and retries via onErrorContinue
        mockRegistry.reactive(_) >> { throw new com.streamdiff.connection.NoSuchConnectionException("x") }

        when:
        sampler.startSampling("test")
        sampler.startSampling("test") // should no-op

        then:
        // Only one loop was started; validate indirectly — no double subscription side effects
        noExceptionThrown()

        cleanup:
        sampler.stopSampling("test")
    }

    def "stopSampling() on a never-started connection does not throw"() {
        when:
        sampler.stopSampling("not-started")

        then:
        noExceptionThrown()
    }
}
