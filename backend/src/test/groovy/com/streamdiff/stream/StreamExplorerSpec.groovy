package com.streamdiff.stream

import com.streamdiff.connection.ConnectionRegistry
import io.lettuce.core.KeyScanCursor
import io.lettuce.core.ScanArgs
import io.lettuce.core.api.reactive.RedisReactiveCommands
import reactor.core.publisher.Flux
import reactor.core.publisher.Mono
import reactor.test.StepVerifier
import spock.lang.Specification
import spock.lang.Subject

class StreamExplorerSpec extends Specification {

    ConnectionRegistry mockRegistry = Mock(ConnectionRegistry)
    RedisReactiveCommands<String, String> mockRx = Mock(RedisReactiveCommands)

    @Subject
    StreamExplorer explorer = new StreamExplorer(mockRegistry)

    // In Lettuce 6.3.x xinfoGroups() returns Flux<Object> where each Object
    // is a List<Object> with alternating field-name / field-value pairs.
    private static List<Object> rawGroup(String name, long pending, long consumers,
                                          String lastId, Long lag) {
        def fields = ["name", name, "pending", pending, "consumers", consumers,
                      "last-delivered-id", lastId]
        if (lag != null) fields += ["lag", lag]
        return fields
    }

    def "listStreams() returns empty when SCAN yields no stream keys"() {
        given:
        def emptyCursor = Stub(KeyScanCursor) {
            getKeys()    >> []
            isFinished() >> true
        }
        mockRegistry.reactive("test") >> mockRx
        mockRx.scan(_ as ScanArgs)   >> Mono.just(emptyCursor)

        when:
        def result = explorer.listStreams("test")

        then:
        StepVerifier.create(result)
                    .verifyComplete()
    }

    def "listGroups() maps raw XINFO GROUPS response onto GroupInfo record"() {
        given:
        def raw = rawGroup("orders-processor", 42L, 3L, "1700000000000-0", 42L)
        mockRegistry.reactive("prod") >> mockRx
        mockRx.xinfoGroups("orders")  >> Flux.just((Object) raw)

        when:
        def result = explorer.listGroups("prod", "orders")

        then:
        StepVerifier.create(result)
                    .assertNext { groups ->
                        assert groups.size() == 1
                        def g = groups[0]
                        assert g.name()      == "orders-processor"
                        assert g.pelCount()  == 42L
                        assert g.consumers() == 3L
                        assert g.health()    == "green"
                    }
                    .verifyComplete()
    }

    def "listGroups() colours lag >= 1000 as red"() {
        given:
        def raw = rawGroup("slow-group", 2000L, 1L, "1-0", 2000L)
        mockRegistry.reactive("prod") >> mockRx
        mockRx.xinfoGroups("events")  >> Flux.just((Object) raw)

        when:
        def result = explorer.listGroups("prod", "events")

        then:
        StepVerifier.create(result)
                    .assertNext { groups ->
                        assert groups[0].health() == "red"
                    }
                    .verifyComplete()
    }

    def "ack() delegates to xack and returns acknowledged count"() {
        given:
        mockRegistry.reactive("prod") >> mockRx
        mockRx.xack("orders", "processor", "1-0", "2-0") >> Mono.just(2L)

        when:
        def result = explorer.ack("prod", "orders", "processor", ["1-0", "2-0"])

        then:
        StepVerifier.create(result)
                    .expectNext(2L)
                    .verifyComplete()
    }
}
