package com.zoomable.gateway;

public class JobInfo {
    public final String jobId;
    public final String fileName;
    public final String operation;
    public final int percent;
    public final long fileSize;
    public final long timestamp;

    public String status;
    public Long completedAt;
    public Integer imageId;
    public String downloadUrl;
    public String error;

    public JobInfo(String jobId, String fileName, String operation,
                   int percent, long fileSize, long timestamp) {
        this.jobId = jobId;
        this.fileName = fileName;
        this.operation = operation;
        this.percent = percent;
        this.fileSize = fileSize;
        this.timestamp = timestamp;
        this.status = "PENDING";
    }
}
