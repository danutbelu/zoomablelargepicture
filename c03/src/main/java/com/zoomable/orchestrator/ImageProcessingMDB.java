package com.zoomable.orchestrator;

import com.zoomable.processor.ImageProcessorRemote;
import jakarta.annotation.Resource;
import jakarta.ejb.ActivationConfigProperty;
import jakarta.ejb.MessageDriven;
import jakarta.ejb.MessageDrivenContext;
import jakarta.jms.*;
import org.json.JSONObject;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Base64;
import java.util.concurrent.*;
import java.util.logging.Logger;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import javax.naming.Context;
import javax.naming.InitialContext;

import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.EntityUtils;

@MessageDriven(
    name = "ImageProcessingMDB",
    activationConfig = {
        @ActivationConfigProperty(propertyName = "destinationType", propertyValue = "jakarta.jms.Topic"),
        @ActivationConfigProperty(propertyName = "destination", propertyValue = "image.processing"),
        @ActivationConfigProperty(propertyName = "acknowledgeMode", propertyValue = "Auto-acknowledge")
    }
)
public class ImageProcessingMDB implements MessageListener {

    private static final Logger logger = Logger.getLogger(ImageProcessingMDB.class.getName());
    private static final String C04_HOST = "c04";
    private static final String C05_HOST = "c05";
    private static final int RMI_PORT = 1099;
    private static final String C04_SERVICE_NAME = "TopHalfProcessor";
    private static final String C05_SERVICE_NAME = "BottomHalfProcessor";
    private static final String C06_API_URL = "http://c06:3000/api/images";
    private static final String C01_CALLBACK_URL = "http://c01:8080/api/job-complete";

    @Resource
    private MessageDrivenContext mdc;

    @Override
    public void onMessage(Message message) {
        System.out.println("============================================");
        System.out.println("[MDB] MESSAGE RECEIVED!");
        System.out.println("[MDB] Time: " + new java.util.Date());
        System.out.println("[MDB] Thread: " + Thread.currentThread().getName());
        System.out.println("============================================");

        String jobId = null;
        try {
            if (!(message instanceof TextMessage)) {
                System.out.println("[MDB] ERROR: Not a TextMessage, got: " + message.getClass().getName());
                return;
            }

            TextMessage textMessage = (TextMessage) message;
            String content = textMessage.getText();
            System.out.println("[MDB] Content length: " + content.length());

            // Parse JSON message
            JSONObject json = new JSONObject(content);
            jobId = json.getString("jobId");
            String operation = json.getString("operation");
            int percent = json.getInt("percent");
            String imageDataBase64 = json.getString("imageData");

            System.out.println("[MDB] Parsed - JobID: " + jobId);
            System.out.println("[MDB] Operation: " + operation + ", Percent: " + percent);

            // Decode base64 image data
            byte[] imageData = Base64.getDecoder().decode(imageDataBase64);
            System.out.println("[MDB] Decoded image data: " + imageData.length + " bytes");

            // Parse BMP header to get actual dimensions
            int[] dimensions = parseBMPDimensions(imageData);
            int width = dimensions[0];
            int height = dimensions[1];
            int headerSize = dimensions[2];

            System.out.println("[MDB] BMP dimensions: " + width + "x" + height + ", header: " + headerSize + " bytes");

            // Validate expected output size before processing
            long expectedWidth = (long)width * percent / 100;
            long expectedHeight = (long)height * percent / 100;
            long expectedRowSize = (expectedWidth * 3 + 3) / 4 * 4;
            long expectedSize = expectedRowSize * expectedHeight;

            System.out.println("[MDB] Expected output dimensions: " + expectedWidth + "x" + expectedHeight);
            System.out.println("[MDB] Expected output size: " + (expectedSize / 1024 / 1024) + " MB");

            // Warn if output will be very large (but don't fail - let the actual processing handle it)
            if (expectedSize > 100 * 1024 * 1024) {
                System.out.println("[MDB] ⚠ Warning: Output image will be large (" + (expectedSize / 1024 / 1024) + " MB). Processing may take longer.");
            }

            if (expectedSize > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Output image would be too large (" + (expectedSize / 1024 / 1024) + " MB). Maximum is ~2047 MB. Try a smaller zoom percentage or smaller input image.");
            }

            // Split image into top and bottom halves
            int halfHeight = height / 2;
            byte[] topHalf = extractImageHalf(imageData, width, height, headerSize, true);
            byte[] bottomHalf = extractImageHalf(imageData, width, height, headerSize, false);

            System.out.println("[MDB] Split image - Top: " + topHalf.length + " bytes, Bottom: " + bottomHalf.length + " bytes");
            System.out.println("[MDB] Starting parallel RMI processing...");

            // Process with both RMI servers in parallel
            ExecutorService executor = Executors.newFixedThreadPool(2);

            Future<byte[]> c04Future = executor.submit(() -> {
                try {
                    return processWithRMI(C04_HOST, C04_SERVICE_NAME, topHalf, operation, percent,
                                         width, halfHeight, "C04-TOP");
                } catch (Exception e) {
                    System.err.println("[MDB] C04 failed: " + e.getMessage());
                    e.printStackTrace();
                    throw e;
                }
            });

            Future<byte[]> c05Future = executor.submit(() -> {
                try {
                    return processWithRMI(C05_HOST, C05_SERVICE_NAME, bottomHalf, operation, percent,
                                         width, height - halfHeight, "C05-BOTTOM");
                } catch (Exception e) {
                    System.err.println("[MDB] C05 failed: " + e.getMessage());
                    e.printStackTrace();
                    throw e;
                }
            });

            // Adjust timeout based on expected output size (larger images need more time)
            int timeoutSeconds = 60;
            if (expectedSize > 10 * 1024 * 1024) {
                timeoutSeconds = 120; // 2 minutes for images > 10MB
            }
            if (expectedSize > 50 * 1024 * 1024) {
                timeoutSeconds = 180; // 3 minutes for images > 50MB
            }

            System.out.println("[MDB] Waiting for RMI results (" + timeoutSeconds + "s timeout)...");

            // Wait for both results
            byte[] c04Result = c04Future.get(timeoutSeconds, TimeUnit.SECONDS);
            byte[] c05Result = c05Future.get(timeoutSeconds, TimeUnit.SECONDS);

            executor.shutdown();

            System.out.println("[MDB] C04 result: " + c04Result.length + " bytes");
            System.out.println("[MDB] C05 result: " + c05Result.length + " bytes");

            // Merge the two halves back together
            byte[] finalImage = mergeImageHalves(c04Result, c05Result);
            System.out.println("[MDB] Merged final image: " + finalImage.length + " bytes");

            // Store in database (TODO: implement actual storage)
            storeInDatabase(jobId, finalImage, operation, percent);

            // Publish completion (simplified - just log for now)
            System.out.println("[MDB] ✓ Processing completed successfully for job: " + jobId);
            System.out.println("[MDB] ✓ Image processed: " + operation + " " + percent + "%");

        } catch (TimeoutException e) {
            System.err.println("[MDB] ✗ Timeout waiting for RMI response");
            e.printStackTrace();
            mdc.setRollbackOnly();
        } catch (ExecutionException e) {
            System.err.println("[MDB] ✗ RMI execution failed:");
            e.printStackTrace();
            if (e.getCause() != null) {
                System.err.println("[MDB] Root cause: " + e.getCause().getMessage());
                e.getCause().printStackTrace();
            }
            mdc.setRollbackOnly();
        } catch (JMSException e) {
            System.err.println("[MDB] ✗ JMS Exception:");
            e.printStackTrace();
            mdc.setRollbackOnly();
        } catch (Exception e) {
            System.err.println("[MDB] ✗ Unexpected exception:");
            e.printStackTrace();
            mdc.setRollbackOnly();
        }
    }

    private byte[] processWithRMI(String host, String serviceName, byte[] imageData, String operation,
                                   int percent, int width, int height, String serverLabel) throws Exception {
        System.out.println("[MDB] → Connecting to " + serverLabel + " at " + host + ":" + RMI_PORT);
        System.out.println("[MDB] → Looking for service: " + serviceName);

        try {
            Registry registry = LocateRegistry.getRegistry(host, RMI_PORT);
            System.out.println("[MDB] → Registry obtained for " + serverLabel);

            ImageProcessorRemote processor = (ImageProcessorRemote) registry.lookup(serviceName);
            System.out.println("[MDB] → Service lookup successful for " + serverLabel + " (" + serviceName + ")");

            // Health check
            String pingResponse = processor.ping();
            System.out.println("[MDB] → " + serverLabel + " ping response: " + pingResponse);

            // Get server info
            String serverInfo = processor.getServerInfo();
            System.out.println("[MDB] → " + serverLabel + " info: " + serverInfo);

            // Process image
            System.out.println("[MDB] → Calling processImageRegion on " + serverLabel +
                             " (image size: " + imageData.length + " bytes)");

            byte[] result = processor.processImageRegion(imageData, operation, percent, width, height);

            System.out.println("[MDB] ✓ " + serverLabel + " processed successfully: " + result.length + " bytes returned");

            return result;

        } catch (java.rmi.NotBoundException e) {
            System.err.println("[MDB] ✗ Service 'ImageProcessor' not bound on " + serverLabel);
            throw new Exception("RMI service not found on " + serverLabel + ": " + e.getMessage(), e);
        } catch (java.rmi.ConnectException e) {
            System.err.println("[MDB] ✗ Cannot connect to RMI registry on " + serverLabel + " at " + host + ":" + RMI_PORT);
            throw new Exception("RMI connection failed to " + serverLabel + ": " + e.getMessage(), e);
        } catch (Exception e) {
            System.err.println("[MDB] ✗ RMI call failed for " + serverLabel + ": " + e.getClass().getName() + ": " + e.getMessage());
            throw e;
        }
    }

    private void storeInDatabase(String jobId, byte[] imageData, String operation, int percent) throws Exception {
        System.out.println("[MDB] → Storing in database - JobID: " + jobId + ", Size: " + imageData.length + " bytes");

        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost httpPost = new HttpPost(C06_API_URL);

            // Build multipart entity with image and metadata
            MultipartEntityBuilder builder = MultipartEntityBuilder.create();
            builder.addBinaryBody("image", imageData, ContentType.APPLICATION_OCTET_STREAM, "processed.bmp");
            builder.addTextBody("jobId", jobId, ContentType.TEXT_PLAIN);
            builder.addTextBody("operation", operation, ContentType.TEXT_PLAIN);
            builder.addTextBody("percent", String.valueOf(percent), ContentType.TEXT_PLAIN);

            httpPost.setEntity(builder.build());

            System.out.println("[MDB] → Sending POST request to C06: " + C06_API_URL);

            try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                int statusCode = response.getCode();
                String responseBody = EntityUtils.toString(response.getEntity());

                System.out.println("[MDB] → C06 response status: " + statusCode);
                System.out.println("[MDB] → C06 response body: " + responseBody);

                if (statusCode >= 200 && statusCode < 300) {
                    System.out.println("[MDB] ✓ Image successfully stored in C06 database");

                    // Parse response to get imageId
                    JSONObject responseJson = new JSONObject(responseBody);
                    String imageId = responseJson.optString("imageId", "unknown");
                    System.out.println("[MDB] ✓ Image ID: " + imageId);

                    // Notify C01 Gateway about job completion
                    notifyGatewayJobComplete(jobId, imageId, operation, percent);
                } else {
                    throw new Exception("C06 returned error status: " + statusCode + ", body: " + responseBody);
                }
            }
        } catch (Exception e) {
            System.err.println("[MDB] ✗ Failed to store image in database: " + e.getMessage());
            e.printStackTrace();
            throw e;
        }
    }

    /**
     * Notify C01 Gateway that job has completed
     */
    private void notifyGatewayJobComplete(String jobId, String imageId, String operation, int percent) {
        try {
            System.out.println("[MDB] → Notifying C01 Gateway about job completion: " + jobId);

            try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
                HttpPost httpPost = new HttpPost(C01_CALLBACK_URL);
                httpPost.setHeader("Content-Type", "application/json");

                // Build JSON payload
                JSONObject payload = new JSONObject();
                payload.put("jobId", jobId);
                payload.put("imageId", imageId);
                payload.put("operation", operation);
                payload.put("percent", percent);
                payload.put("status", "COMPLETED");
                payload.put("downloadUrl", "http://localhost:3000/images/" + imageId);

                httpPost.setEntity(new org.apache.hc.core5.http.io.entity.StringEntity(
                    payload.toString(),
                    ContentType.APPLICATION_JSON
                ));

                System.out.println("[MDB] → Sending notification to C01: " + C01_CALLBACK_URL);
                System.out.println("[MDB] → Payload: " + payload.toString());

                try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                    int statusCode = response.getCode();
                    System.out.println("[MDB] → C01 callback response status: " + statusCode);

                    if (statusCode >= 200 && statusCode < 300) {
                        System.out.println("[MDB] ✓ Successfully notified C01 Gateway");
                    } else {
                        System.err.println("[MDB] ⚠ C01 callback returned non-success status: " + statusCode);
                    }
                }
            }
        } catch (Exception e) {
            // Don't fail the job if notification fails - the image is already stored
            System.err.println("[MDB] ⚠ Failed to notify C01 Gateway (non-fatal): " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Parse BMP header to extract image dimensions
     * Returns: [width, height, headerSize]
     */
    private int[] parseBMPDimensions(byte[] bmpData) {
        // BMP header structure:
        // Offset 0: 'BM' signature (2 bytes)
        // Offset 10: Offset to pixel data (4 bytes)
        // Offset 18: Image width (4 bytes, little-endian)
        // Offset 22: Image height (4 bytes, little-endian)

        if (bmpData.length < 54) {
            throw new IllegalArgumentException("Invalid BMP file: too small");
        }

        // Check BMP signature
        if (bmpData[0] != 'B' || bmpData[1] != 'M') {
            throw new IllegalArgumentException("Not a valid BMP file");
        }

        // Read pixel data offset (little-endian)
        int headerSize = (bmpData[10] & 0xFF) |
                        ((bmpData[11] & 0xFF) << 8) |
                        ((bmpData[12] & 0xFF) << 16) |
                        ((bmpData[13] & 0xFF) << 24);

        // Read width (little-endian)
        int width = (bmpData[18] & 0xFF) |
                   ((bmpData[19] & 0xFF) << 8) |
                   ((bmpData[20] & 0xFF) << 16) |
                   ((bmpData[21] & 0xFF) << 24);

        // Read height (little-endian, can be negative for top-down BMPs)
        int height = (bmpData[22] & 0xFF) |
                    ((bmpData[23] & 0xFF) << 8) |
                    ((bmpData[24] & 0xFF) << 16) |
                    ((bmpData[25] & 0xFF) << 24);

        height = Math.abs(height); // Handle negative height (top-down BMPs)

        return new int[]{width, height, headerSize};
    }

    /**
     * Extract top or bottom half of BMP image
     * Creates a new BMP file with updated header
     */
    private byte[] extractImageHalf(byte[] originalBmp, int width, int height,
                                     int headerSize, boolean topHalf) {

        // Calculate row size (must be multiple of 4 bytes)
        int bytesPerPixel = 3; // 24-bit BMP

        // Use long to prevent overflow in intermediate calculations
        long rowSizeLong = ((long)width * bytesPerPixel + 3) / 4 * 4;
        if (rowSizeLong > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Image too wide: row size exceeds maximum (" + rowSizeLong + " bytes)");
        }
        int rowSize = (int) rowSizeLong;

        // Calculate half height
        int halfHeight = height / 2;
        int otherHalfHeight = height - halfHeight;
        int extractHeight = topHalf ? halfHeight : otherHalfHeight;

        // Calculate new image size with overflow protection
        long newPixelDataSizeLong = (long)rowSize * extractHeight;
        if (newPixelDataSizeLong > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Image too large: pixel data size exceeds maximum (" + newPixelDataSizeLong + " bytes)");
        }
        int newPixelDataSize = (int) newPixelDataSizeLong;

        long newFileSizeLong = (long)headerSize + newPixelDataSize;
        if (newFileSizeLong > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Image too large: file size exceeds maximum (" + newFileSizeLong + " bytes)");
        }
        int newFileSize = (int) newFileSizeLong;

        // Create new BMP byte array
        byte[] halfBmp = new byte[newFileSize];

        // Copy header
        System.arraycopy(originalBmp, 0, halfBmp, 0, headerSize);

        // Update file size in header (offset 2, 4 bytes, little-endian)
        halfBmp[2] = (byte) (newFileSize & 0xFF);
        halfBmp[3] = (byte) ((newFileSize >> 8) & 0xFF);
        halfBmp[4] = (byte) ((newFileSize >> 16) & 0xFF);
        halfBmp[5] = (byte) ((newFileSize >> 24) & 0xFF);

        // Update height in header (offset 22, 4 bytes, little-endian)
        halfBmp[22] = (byte) (extractHeight & 0xFF);
        halfBmp[23] = (byte) ((extractHeight >> 8) & 0xFF);
        halfBmp[24] = (byte) ((extractHeight >> 16) & 0xFF);
        halfBmp[25] = (byte) ((extractHeight >> 24) & 0xFF);

        // Update image size in header (offset 34, 4 bytes, little-endian)
        halfBmp[34] = (byte) (newPixelDataSize & 0xFF);
        halfBmp[35] = (byte) ((newPixelDataSize >> 8) & 0xFF);
        halfBmp[36] = (byte) ((newPixelDataSize >> 16) & 0xFF);
        halfBmp[37] = (byte) ((newPixelDataSize >> 24) & 0xFF);

        // Copy pixel data
        // BMP rows are stored bottom-to-top
        if (topHalf) {
            // Top half: copy rows from middle to top (in BMP = bottom half of pixel data)
            int sourceStart = headerSize + (rowSize * otherHalfHeight);
            System.arraycopy(originalBmp, sourceStart, halfBmp, headerSize, newPixelDataSize);
        } else {
            // Bottom half: copy rows from bottom to middle (in BMP = top half of pixel data)
            System.arraycopy(originalBmp, headerSize, halfBmp, headerSize, newPixelDataSize);
        }

        return halfBmp;
    }

    /**
     * Merge two processed BMP halves back into one image
     */
    private byte[] mergeImageHalves(byte[] topHalfBmp, byte[] bottomHalfBmp) throws Exception {

        // Parse dimensions of both halves
        int[] topDims = parseBMPDimensions(topHalfBmp);
        int topWidth = topDims[0];
        int topHeight = topDims[1];
        int topHeaderSize = topDims[2];

        int[] bottomDims = parseBMPDimensions(bottomHalfBmp);
        int bottomWidth = bottomDims[0];
        int bottomHeight = bottomDims[1];
        int bottomHeaderSize = bottomDims[2];

        // Validate that widths match
        if (topWidth != bottomWidth) {
            throw new Exception("Width mismatch: top=" + topWidth + ", bottom=" + bottomWidth);
        }

        int width = topWidth;
        int totalHeight = topHeight + bottomHeight;

        // Calculate row size with overflow protection
        int bytesPerPixel = 3;
        long rowSizeLong = ((long)width * bytesPerPixel + 3) / 4 * 4;
        if (rowSizeLong > Integer.MAX_VALUE) {
            throw new Exception("Merged image too wide: row size exceeds maximum (" + rowSizeLong + " bytes)");
        }
        int rowSize = (int) rowSizeLong;

        // Calculate merged image size with overflow protection
        long mergedPixelDataSizeLong = (long)rowSize * totalHeight;
        if (mergedPixelDataSizeLong > Integer.MAX_VALUE) {
            throw new Exception("Merged image too large: pixel data size exceeds maximum (" + mergedPixelDataSizeLong + " bytes)");
        }
        int mergedPixelDataSize = (int) mergedPixelDataSizeLong;

        long mergedFileSizeLong = (long)topHeaderSize + mergedPixelDataSize;
        if (mergedFileSizeLong > Integer.MAX_VALUE) {
            throw new Exception("Merged image too large: file size exceeds maximum (" + mergedFileSizeLong + " bytes)");
        }
        int mergedFileSize = (int) mergedFileSizeLong;

        // Create merged BMP
        byte[] mergedBmp = new byte[mergedFileSize];

        // Copy header from top half
        System.arraycopy(topHalfBmp, 0, mergedBmp, 0, topHeaderSize);

        // Update file size
        mergedBmp[2] = (byte) (mergedFileSize & 0xFF);
        mergedBmp[3] = (byte) ((mergedFileSize >> 8) & 0xFF);
        mergedBmp[4] = (byte) ((mergedFileSize >> 16) & 0xFF);
        mergedBmp[5] = (byte) ((mergedFileSize >> 24) & 0xFF);

        // Update height
        mergedBmp[22] = (byte) (totalHeight & 0xFF);
        mergedBmp[23] = (byte) ((totalHeight >> 8) & 0xFF);
        mergedBmp[24] = (byte) ((totalHeight >> 16) & 0xFF);
        mergedBmp[25] = (byte) ((totalHeight >> 24) & 0xFF);

        // Update image size
        mergedBmp[34] = (byte) (mergedPixelDataSize & 0xFF);
        mergedBmp[35] = (byte) ((mergedPixelDataSize >> 8) & 0xFF);
        mergedBmp[36] = (byte) ((mergedPixelDataSize >> 16) & 0xFF);
        mergedBmp[37] = (byte) ((mergedPixelDataSize >> 24) & 0xFF);

        // Copy pixel data (remember: BMP stores rows bottom-to-top)
        // Bottom half goes first in the pixel data
        int bottomPixelDataSize = rowSize * bottomHeight;
        System.arraycopy(bottomHalfBmp, bottomHeaderSize, mergedBmp, topHeaderSize, bottomPixelDataSize);

        // Top half goes second
        int topPixelDataSize = rowSize * topHeight;
        System.arraycopy(topHalfBmp, topHeaderSize, mergedBmp, topHeaderSize + bottomPixelDataSize, topPixelDataSize);

        return mergedBmp;
    }
}
