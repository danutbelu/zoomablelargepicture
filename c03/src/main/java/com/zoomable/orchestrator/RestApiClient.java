package com.zoomable.orchestrator;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;

/**
 * REST API Client for communicating with C06 (Node.js server)
 */
public class RestApiClient {

    private static final Logger logger = LoggerFactory.getLogger(RestApiClient.class);
    private static final Gson gson = new Gson();

    /**
     * Upload processed image to C06 MySQL database
     *
     * @param apiUrl The C06 API endpoint (e.g., http://c06:3000/api/images)
     * @param imageData Processed image bytes
     * @param jobId Job identifier
     * @param operation Zoom operation performed
     * @param percent Zoom percentage
     * @return Database image ID
     */
    public int uploadImage(String apiUrl, byte[] imageData, String jobId,
                          String operation, int percent) throws Exception {
        logger.info("Uploading image to C06: {} bytes", imageData.length);

        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {

            HttpPost uploadFile = new HttpPost(apiUrl);

            // Build multipart request
            MultipartEntityBuilder builder = MultipartEntityBuilder.create();
            builder.addBinaryBody("image",
                                new ByteArrayInputStream(imageData),
                                ContentType.APPLICATION_OCTET_STREAM,
                                "processed_" + jobId + ".bmp");
            builder.addTextBody("jobId", jobId, ContentType.TEXT_PLAIN);
            builder.addTextBody("operation", operation, ContentType.TEXT_PLAIN);
            builder.addTextBody("percent", String.valueOf(percent), ContentType.TEXT_PLAIN);

            HttpEntity multipart = builder.build();
            uploadFile.setEntity(multipart);

            // Execute request
            try (CloseableHttpResponse response = httpClient.execute(uploadFile)) {
                int statusCode = response.getCode();
                String responseBody = EntityUtils.toString(response.getEntity());

                logger.info("C06 Response: HTTP {}, Body: {}", statusCode, responseBody);

                if (statusCode == 200 || statusCode == 201) {
                    // Parse response to get image ID
                    JsonObject jsonResponse = gson.fromJson(responseBody, JsonObject.class);
                    int imageId = jsonResponse.get("imageId").getAsInt();
                    logger.info("Image uploaded successfully with ID: {}", imageId);
                    return imageId;
                } else {
                    throw new Exception("Failed to upload image. HTTP " + statusCode + ": " + responseBody);
                }
            }
        }
    }

    /**
     * Test connection to C06
     */
    public boolean testConnection(String baseUrl) {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost request = new HttpPost(baseUrl + "/health");
            try (CloseableHttpResponse response = httpClient.execute(request)) {
                return response.getCode() == 200;
            }
        } catch (Exception e) {
            logger.error("Connection test failed", e);
            return false;
        }
    }
}
