package com.streamdiff.connection;

public class NoSuchConnectionException extends RuntimeException {

    private final String name;

    public NoSuchConnectionException(String name) {
        super("No connection registered with name: " + name);
        this.name = name;
    }

    public String getName() {
        return name;
    }
}
