package com.zoomable.processor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;

/**
 * RMI Server Implementation for Image Processing
 * Processes image regions (top or bottom half)
 */
public class ImageProcessorImpl extends UnicastRemoteObject implements ImageProcessorRemote {

    public static final String ZOOM_IN = "ZOOM_IN";
    public static final String ZOOM_OUT = "ZOOM_OUT";

    private static final Logger logger = LoggerFactory.getLogger(ImageProcessorImpl.class);
    private final String serverName;

    public ImageProcessorImpl(String serverName) throws RemoteException {
        super();

        this.serverName = serverName;
        logger.info("{} initialized", this.serverName);
    }

    @Override
    public byte[] processImageRegion(byte[] imageData, String operation, int percent,
                                    int width, int height) throws RemoteException {
        logger.info("[{}] Processing image region: operation={}, percent={}, size={}x{}",
                   serverName, operation, percent, width, height);

        try {
            // Convert byte array to BufferedImage
            ByteArrayInputStream bais = new ByteArrayInputStream(imageData);
            BufferedImage originalImage = ImageIO.read(bais);

            if (originalImage == null) {
                throw new RemoteException("Failed to read image data");
            }

            // Calculate new dimensions based on zoom percentage
            double zoomFactor = percent / 100.0;
            int newWidth = (int) (width * zoomFactor);
            int newHeight = (int) (height * zoomFactor);

            logger.info("[{}] Original: {}x{}, New: {}x{}, Zoom factor: {}",
                       serverName, width, height, newWidth, newHeight, zoomFactor);

            // Process based on operation
            BufferedImage processedImage;
            if (ZOOM_IN.equalsIgnoreCase(operation)) {
                processedImage = zoomIn(originalImage, newWidth, newHeight);
            } else if (ZOOM_OUT.equalsIgnoreCase(operation)) {
                processedImage = zoomOut(originalImage, newWidth, newHeight);
            } else {
                throw new RemoteException("Invalid operation: " + operation);
            }

            // Convert back to byte array
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(processedImage, "BMP", baos);
            byte[] result = baos.toByteArray();

            logger.info("[{}] Processing complete. Output size: {} bytes", serverName, result.length);

            return result;

        } catch (IOException e) {
            logger.error("[{}] Error processing image", serverName, e);
            throw new RemoteException("Image processing failed: " + e.getMessage(), e);
        }
    }

    /**
     * Zoom In: Scale up the image using bilinear interpolation
     */
    private BufferedImage zoomIn(BufferedImage original, int newWidth, int newHeight) {
        logger.debug("[{}] Performing ZOOM_IN", serverName);

        BufferedImage scaled = new BufferedImage(newWidth, newHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = scaled.createGraphics();

        // Use high-quality rendering
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g2d.drawImage(original, 0, 0, newWidth, newHeight, null);
        g2d.dispose();

        return scaled;
    }

    /**
     * Zoom Out: Scale down the image using area averaging
     */
    private BufferedImage zoomOut(BufferedImage original, int newWidth, int newHeight) {
        logger.debug("[{}] Performing ZOOM_OUT", serverName);

        // Ensure minimum size
        if (newWidth < 1) newWidth = 1;
        if (newHeight < 1) newHeight = 1;

        BufferedImage scaled = new BufferedImage(newWidth, newHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = scaled.createGraphics();

        // Use area averaging for better quality when scaling down
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g2d.drawImage(original, 0, 0, newWidth, newHeight, null);
        g2d.dispose();

        return scaled;
    }

    @Override
    public String ping() throws RemoteException {
        return serverName.concat(" is alive");
    }

    @Override
    public String getServerInfo() throws RemoteException {
        return String.format("%s v1.0.0 - Image Processor", serverName);
    }
}
