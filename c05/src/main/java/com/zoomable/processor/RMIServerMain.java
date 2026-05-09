package com.zoomable.processor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

/**
 * Main class to start the RMI Server
 * Usage: java -jar processor-rmi-server.jar [server-name] [port]
 */
public class RMIServerMain {

    private static final Logger logger = LoggerFactory.getLogger(RMIServerMain.class);
    private static final String DEFAULT_SERVER_NAME = "ImageProcessor";
    private static final int DEFAULT_RMI_PORT = 1099;

    public static void main(String[] args) {
        String serverName = DEFAULT_SERVER_NAME;
        int rmiPort = DEFAULT_RMI_PORT;

        // Parse command line arguments
        if (args.length > 0) {
            serverName = args[0];
        }

        if (args.length > 1) {
            try {
                rmiPort = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                logger.error("Invalid port number: {}, using default: {}", args[1], DEFAULT_RMI_PORT);
            }
        }

        try {
            logger.info("Starting {} on port {}...", serverName, rmiPort);

            // Create and export the RMI registry
            Registry registry = LocateRegistry.createRegistry(rmiPort);
            logger.info("RMI Registry created on port {}", rmiPort);

            // Create the remote object
            ImageProcessorImpl processor = new ImageProcessorImpl(serverName);

            // Bind the remote object to the registry
            registry.rebind(serverName, processor);

            logger.info("========================================");
            logger.info("✓ {} successfully started!", serverName);
            logger.info("  RMI Port: {}", rmiPort);
            logger.info("  Binding name: {}", serverName);
            logger.info("  Ready to accept requests...");
            logger.info("========================================");

            // Keep the server running
            Thread.currentThread().join();

        } catch (Exception e) {
            logger.error("Failed to start RMI server", e);
            System.exit(1);
        }
    }
}
