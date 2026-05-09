package com.zoomable.processor;

import java.rmi.Remote;
import java.rmi.RemoteException;

/**
 * RMI Remote Interface for Image Processing
 * Both C04 and C05 implement this interface
 */
public interface ImageProcessorRemote extends Remote {

    /**
     * Process an image region with zoom operation
     *
     * @param imageData Raw BMP image data (partial region)
     * @param operation Zoom operation: "ZOOM_IN" or "ZOOM_OUT"
     * @param percent Zoom percentage (e.g., 50 means 50% zoom, 200 means 200% zoom)
     * @param width Original width of the image region
     * @param height Original height of the image region
     * @return Processed image data as byte array
     * @throws RemoteException if RMI communication fails
     */
    byte[] processImageRegion(byte[] imageData, String operation, int percent,
                             int width, int height) throws RemoteException;

    /**
     * Health check to verify RMI server is running
     * @return Server status message
     * @throws RemoteException if RMI communication fails
     */
    String ping() throws RemoteException;

    /**
     * Get server information (for debugging)
     * @return Server name and version
     * @throws RemoteException if RMI communication fails
     */
    String getServerInfo() throws RemoteException;
}
