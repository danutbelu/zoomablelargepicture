package com.zoomable.gateway;

public class UploadResponse {
    public final String jobId;
    public final String status;
    public final String message;

    public UploadResponse(String jobId, String status, String message) {
        this.jobId = jobId;
        this.status = status;
        this.message = message;
    }
}
