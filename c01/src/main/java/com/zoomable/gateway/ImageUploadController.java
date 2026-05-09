package com.zoomable.gateway;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import io.javalin.http.Context;
import io.javalin.http.UploadedFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * REST API Controller for image upload and job management
 */
public class ImageUploadController {

    private static final Logger logger = LoggerFactory.getLogger(ImageUploadController.class);
    private static final Gson gson = new Gson();

    // Configuration
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
        "image/bmp",
        "image/x-bmp",
        "image/x-ms-bmp"
    );

    // Dependencies
    private final JMSPublisher jmsPublisher;
    private final WebSocketHandler webSocketHandler;

    // In-memory job tracking
    private final Map<String, JobInfo> jobs = new ConcurrentHashMap<>();

    public ImageUploadController(JMSPublisher jmsPublisher, WebSocketHandler webSocketHandler) {
        this.jmsPublisher = jmsPublisher;
        this.webSocketHandler = webSocketHandler;
    }

    /**
     * Handle file upload
     * POST /api/upload
     */
    public void handleUpload(Context ctx) {
        try {
            logger.info("=== Received upload request ===");

            // Get uploaded file
            UploadedFile uploadedFile = ctx.uploadedFile("image");
            if (uploadedFile == null) {
                ctx.status(400).json(new ErrorResponse("No file uploaded"));
				
                return;
            }

            // Get parameters
            String operation = ctx.formParam("operation");
            String percentStr = ctx.formParam("percent");

            // Validate parameters
            if (operation == null || percentStr == null) {
                ctx.status(400).json(new ErrorResponse("Missing required parameters: operation, percent"));
				
                return;
            }

            int percent;
            try {
                percent = Integer.parseInt(percentStr);
            } catch (NumberFormatException e) {
                ctx.status(400).json(new ErrorResponse("Invalid percent value"));
				
                return;
            }

            // Validate operation
            if (!operation.equalsIgnoreCase("ZOOM_IN") && !operation.equalsIgnoreCase("ZOOM_OUT")) {
                ctx.status(400).json(new ErrorResponse("Invalid operation. Must be ZOOM_IN or ZOOM_OUT"));
				
                return;
            }

            // Validate percent range
            if (percent < 10 || percent > 500) {
                ctx.status(400).json(new ErrorResponse("Percent must be between 10 and 500"));
				
                return;
            }

            // Validate MIME type
            String contentType = uploadedFile.contentType();
            if (contentType == null || !ALLOWED_MIME_TYPES.contains(contentType.toLowerCase())) {
                ctx.status(400).json(new ErrorResponse("Invalid file type. Only Bitmap(BMP) images are allowed"));
				
                return;
            }

            logger.info("File: {}, Size: {} bytes, Type: {}",
                       uploadedFile.filename(), uploadedFile.size(), contentType);
            logger.info("Operation: {}, Percent: {}", operation, percent);

            // Generate job ID
            String jobId = UUID.randomUUID().toString();

            // Read file content
            byte[] imageData = uploadedFile.content().readAllBytes();

            // Create job info
            JobInfo job = new JobInfo(
                jobId,
                uploadedFile.filename(),
                operation,
                percent,
                imageData.length,
                System.currentTimeMillis()
            );
            jobs.put(jobId, job);

            logger.info("Created job: {}", jobId);

            // Publish to JMS Topic
            boolean published = jmsPublisher.publishImageProcessingRequest(
                jobId,
                imageData,
                operation,
                percent
            );

            if (!published) {
                job.status = "FAILED";
                job.error = "Failed to publish to JMS";
                ctx.status(500).json(new ErrorResponse("Failed to publish message to processing queue"));
				
                return;
            }

            logger.info("Published job {} to JMS Topic", jobId);

            // Update job status
            job.status = "PROCESSING";

            // Send response
            UploadResponse response = new UploadResponse(jobId, "PROCESSING", "Image uploaded and queued for processing");
            ctx.status(200).json(response);

            logger.info("Upload successful: {}", jobId);

        } catch (Exception e) {
            logger.error("Error handling upload", e);
            ctx.status(500).json(new ErrorResponse("Internal server error: " + e.getMessage()));
        }
    }

    /**
     * Get job status
     * GET /api/status/{jobId}
     */
    public void handleStatus(Context ctx) {
        String jobId = ctx.pathParam("jobId");
        logger.info("Status request for job: {}", jobId);

        JobInfo job = jobs.get(jobId);
        if (job == null) {
            ctx.status(404).json(new ErrorResponse("Job not found"));
			
            return;
        }

        JobStatusResponse response = new JobStatusResponse(job);
        ctx.json(response);
    }

    /**
     * Get list of recent jobs
     * GET /api/jobs
     */
    public void handleJobs(Context ctx) {
        logger.info("Jobs list request");

        // Get limit parameter (default 10)
        int limit = ctx.queryParamAsClass("limit", Integer.class).getOrDefault(10);

        // Sort jobs by timestamp (newest first)
        List<JobInfo> sortedJobs = new ArrayList<>(jobs.values());
        sortedJobs.sort((a, b) -> Long.compare(b.timestamp, a.timestamp));

        // Limit results
        List<JobInfo> limitedJobs = sortedJobs.stream().limit(limit).toList();

        ctx.json(new JobsListResponse(limitedJobs));
    }

    /**
     * Handle job completion callback from C03
     * POST /api/job-complete
     */
    public void handleJobComplete(Context ctx) {
        try {
            logger.info("Received job completion callback");

            // Parse request body
            String body = ctx.body();
            JsonObject json = gson.fromJson(body, JsonObject.class);

            String jobId = json.get("jobId").getAsString();
            String imageId = json.get("imageId").getAsString();
            String status = json.get("status").getAsString();

            // Always construct the correct download URL
            String downloadUrl = "http://localhost:3000/images/" + imageId;

            logger.info("Job completion: jobId={}, imageId={}, status={}", jobId, imageId, status);

            // Update job status
            JobInfo job = jobs.get(jobId);
            if (job != null) {
                job.status = status;
                job.imageId = Integer.parseInt(imageId);
                job.downloadUrl = downloadUrl;
                job.completedAt = System.currentTimeMillis();

                logger.info("Updated job {} status to {}", jobId, status);

                // Broadcast to WebSocket clients
                JsonObject wsMessage = new JsonObject();
                wsMessage.addProperty("type", "job-complete");
                wsMessage.addProperty("jobId", jobId);
                wsMessage.addProperty("imageId", imageId);
                wsMessage.addProperty("status", status);
                wsMessage.addProperty("downloadUrl", downloadUrl);

                String wsMessageStr = gson.toJson(wsMessage);
                webSocketHandler.broadcast(wsMessageStr);

                logger.info("Broadcasted job completion to WebSocket clients");

                ctx.status(200).json(Map.of("success", true, "message", "Job status updated"));
            } else {
                logger.warn("Job not found: {}", jobId);
                ctx.status(404).json(new ErrorResponse("Job not found"));
            }

        } catch (Exception e) {
            logger.error("Error handling job completion callback", e);
            ctx.status(500).json(new ErrorResponse("Internal server error: " + e.getMessage()));
        }
    }

    /**
     * Update job status (called by JMS subscriber)
     */
    public void updateJobStatus(String jobId, String status, Integer imageId, String downloadUrl) {
        JobInfo job = jobs.get(jobId);
        if (job != null) {
            job.status = status;
            job.imageId = imageId;
            job.downloadUrl = downloadUrl;
            job.completedAt = System.currentTimeMillis();
			
            logger.info("Updated job {} status to {}", jobId, status);
        }
    }

    /**
     * Mark job as failed
     */
    public void markJobFailed(String jobId, String error) {
        JobInfo job = jobs.get(jobId);
        if (job != null) {
            job.status = "FAILED";
            job.error = error;
            job.completedAt = System.currentTimeMillis();
            logger.error("Job {} failed: {}", jobId, error);
        }
    }

    // ===================================
    // Response Classes
    // ===================================

    static class UploadResponse {
        public final String jobId;
        public final String status;
        public final String message;

        public UploadResponse(String jobId, String status, String message) {
            this.jobId = jobId;
            this.status = status;
            this.message = message;
        }
    }

    static class ErrorResponse {
        public final String error;
        public final long timestamp;

        public ErrorResponse(String error) {
            this.error = error;
            this.timestamp = System.currentTimeMillis();
        }
    }

    static class JobStatusResponse {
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

    static class JobsListResponse {
        public final List<JobInfo> jobs;
        public final int count;

        public JobsListResponse(List<JobInfo> jobs) {
            this.jobs = jobs;
            this.count = jobs.size();
        }
    }

    // ===================================
    // Job Info Class
    // ===================================

    public static class JobInfo {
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
}
