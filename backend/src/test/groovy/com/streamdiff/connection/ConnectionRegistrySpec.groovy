package com.streamdiff.connection

import io.lettuce.core.RedisClient
import io.lettuce.core.api.StatefulRedisConnection
import io.lettuce.core.api.sync.RedisCommands
import spock.lang.Specification
import spock.lang.Subject

class ConnectionRegistrySpec extends Specification {

    @Subject
    ConnectionRegistry registry = new ConnectionRegistry()

    def "reactive() throws NoSuchConnectionException for an unknown connection"() {
        when:
        registry.reactive("does-not-exist")

        then:
        def ex = thrown(NoSuchConnectionException)
        ex.name == "does-not-exist"
    }

    def "sync() throws NoSuchConnectionException for an unknown connection"() {
        when:
        registry.sync("missing")

        then:
        thrown(NoSuchConnectionException)
    }

    def "client() throws NoSuchConnectionException for an unknown connection"() {
        when:
        registry.client("missing")

        then:
        thrown(NoSuchConnectionException)
    }

    def "exists() returns false for an unregistered connection name"() {
        expect:
        !registry.exists("phantom")
    }

    def "list() returns empty collection when no connections are registered"() {
        expect:
        registry.list().isEmpty()
    }

    def "deregister() on a non-existent connection completes without error"() {
        when:
        registry.deregister("ghost").block()

        then:
        noExceptionThrown()
    }

    def "register() with a bad URL propagates an error signal"() {
        when:
        // not-a-url is unparseable — Lettuce will throw on RedisURI.create()
        def result = registry.register(new ConnectionRequest("bad", "not-a-url"))
                             .block()

        then:
        thrown(Exception)
    }
}
