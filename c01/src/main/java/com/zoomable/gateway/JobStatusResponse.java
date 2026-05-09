package com.zoomable.gateway;

public class JobStatusResponse {
    public final String jobId;
    public final String fileName;
    public final String operation;
    public final int percent;
    public final String status;
    public final Long timestamp;
    public final Long completedAt;
    public final Integer imageId;
    public final String downloadUrl;
    public final String error;

    public JobStatusResponse(JobInfo job) {
        this.jobId = job.jobId;
        this.fileName = job.fileName;
        this.operation = job.operation;
        this.percent = job.percent;
        this.status = job.status;
        this.timestamp = job.timestamp;
        this.completedAt = job.completedAt;
        this.imageId = job.imageId;
        this.downloadUrl = job.downloadUrl;
        this.error = job.error;
    }
}
