package com.zoomable.gateway;

public class ErrorResponse {
    public final String error;
    public final long timestamp;

    public ErrorResponse(String error) {
        this.error = error;
        this.timestamp = System.currentTimeMillis();
    }
}
