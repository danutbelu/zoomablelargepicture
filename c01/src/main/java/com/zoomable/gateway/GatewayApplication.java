package com.zoomable.gateway;

import io.javalin.Javalin;
import io.javalin.http.staticfiles.Location;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Main application class for C01 - REST API Gateway
 * Handles:
 * - REST API for file uploads
 * - JMS Publisher to C02 Topic
 * - WebSocket server for frontend updates
 */
public class GatewayApplication {

    private static final Logger logger = LoggerFactory.getLogger(GatewayApplication.class);

    // Configuration
    private static final int REST_PORT = 8080;
    private static final int WEBSOCKET_PORT = 8081;
    private static final String JMS_BROKER_URL = "tcp://c02:61616";

    private Javalin app;
    private Javalin wsApp;
    private JMSPublisher jmsPublisher;
    private WebSocketHandler webSocketHandler;

    public static void main(String[] args) {
		logger.info("GatewayApplication.ctor entered.");
        GatewayApplication gateway = new GatewayApplication();
		logger.info("GatewayApplication.ctor starting...");
        gateway.start();
		logger.info("GatewayApplication.ctor started.");
    }

    /**
     * Start the gateway application
     */
    public void start() {
        logger.info("========================================");
        logger.info("  Starting C01 Gateway Application");
        logger.info("========================================");

        try {
            // Initialize components
			logger.info("Calling initializeComponents()...");
            initializeComponents();

            // Start REST API server
			logger.info("Calling startRestServer()...");
            startRestServer();

            // Start WebSocket server
			logger.info("Calling startWebSocketServer()...");
            startWebSocketServer();

            // Add shutdown hook
			logger.info("Calling addShutdownHook()...");
            addShutdownHook();

            logger.info("========================================");
            logger.info("✓ C01 Gateway started successfully!");
            logger.info("  REST API:   http://localhost:{}", REST_PORT);
            logger.info("  WebSocket:  ws://localhost:{}", WEBSOCKET_PORT);
            logger.info("  JMS Broker: {}", JMS_BROKER_URL);
            logger.info("========================================");

        } catch (Exception e) {
            logger.error("Failed to start gateway application", e);
            System.exit(1);
        }
    }

    /**
     * Initialize all components
     */
    private void initializeComponents() throws Exception {
        logger.info("Initializing components...");

        // Initialize WebSocket handler first
        webSocketHandler = new WebSocketHandler();
        logger.info("✓ WebSocket handler initialized");

        // Initialize JMS Publisher with retry
        jmsPublisher = new JMSPublisher(JMS_BROKER_URL);
        int retries = 3;
        for (int i = 1; i <= retries; i++) {
            try {
                jmsPublisher.connect();
                logger.info("✓ JMS Publisher connected to {}", JMS_BROKER_URL);

                break;
            } catch (Exception e) {
                if (i == retries) {
                    throw e;
                }

                logger.warn("JMS connection attempt {}/{} failed, retrying in 5 seconds...", i, retries);
                Thread.sleep(5000);
            }
        }
    }

    /**
     * Start REST API server on port 8080
     */
    private void startRestServer() {
        logger.info("Starting REST API server on port {}...", REST_PORT);

        app = Javalin.create(config -> {
            // Enable CORS for frontend
            config.plugins.enableCors(cors -> {
                cors.add(it -> it.anyHost());
            });

            // Enable request logging
            config.plugins.enableDevLogging();

            // Increase max request size to 500MB for large BMP images
            config.http.maxRequestSize = 500_000_000L;

            // Static files (if serving frontend from here)
            // config.staticFiles.add("/public", Location.CLASSPATH);
        }).before(ctx -> {
            // Add CORS headers manually to all responses
            ctx.header("Access-Control-Allow-Origin", "*");
            ctx.header("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
            ctx.header("Access-Control-Allow-Headers", "Content-Type, Authorization");
            ctx.header("Access-Control-Allow-Credentials", "true");
        });

        // Create controller with dependencies
        ImageUploadController controller = new ImageUploadController(jmsPublisher, webSocketHandler);

        // Register routes
        app.post("/api/upload", controller::handleUpload);
        app.get("/api/status/{jobId}", controller::handleStatus);
        app.get("/api/jobs", controller::handleJobs);
        app.post("/api/job-complete", controller::handleJobComplete);
        app.get("/health", ctx -> ctx.result("OK"));

        // Error handlers
        app.exception(Exception.class, (e, ctx) -> {
            logger.error("Unhandled exception", e);
            ctx.status(500).json(new ErrorResponse(e.getMessage()));
        });

        // Start server on all interfaces
        app.start("0.0.0.0", REST_PORT);
        logger.info("✓ REST API server started on 0.0.0.0:{}", REST_PORT);
    }

    /**
     * Start WebSocket server on port 8081
     */
    private void startWebSocketServer() {
        logger.info("Starting WebSocket server on port {}...", WEBSOCKET_PORT);

        wsApp = Javalin.create(config -> {
            config.plugins.enableDevLogging();
        });

        // WebSocket endpoint
        wsApp.ws("/ws/notifications", ws -> {
            ws.onConnect(ctx -> {
                webSocketHandler.handleConnect(ctx);
            });

            ws.onClose(ctx -> {
                webSocketHandler.handleClose(ctx);
            });

            ws.onError(ctx -> {
                webSocketHandler.handleError(ctx);
            });

            ws.onMessage(ctx -> {
                webSocketHandler.handleMessage(ctx);
            });
        });

        // Health check for WebSocket server
        wsApp.get("/health", ctx -> ctx.result("OK"));

        // Start server on all interfaces
        wsApp.start("0.0.0.0", WEBSOCKET_PORT);
        logger.info("✓ WebSocket server started on 0.0.0.0:{}", WEBSOCKET_PORT);
    }

    /**
     * Add shutdown hook to clean up resources
     */
    private void addShutdownHook() {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            logger.info("Shutting down C01 Gateway...");

            try {
                if (jmsPublisher != null) {
                    jmsPublisher.close();
                    logger.info("✓ JMS Publisher closed");
                }

                if (app != null) {
                    app.stop();
                    logger.info("✓ REST API server stopped");
                }

                if (wsApp != null) {
                    wsApp.stop();
                    logger.info("✓ WebSocket server stopped");
                }

                logger.info("Shutdown complete");
            } catch (Exception e) {
                logger.error("Error during shutdown", e);
            }
        }));
    }

    /**
     * Simple error response class
     */
    static class ErrorResponse {
        public final String error;
        public final long timestamp;

        public ErrorResponse(String error) {
            this.error = error;
            this.timestamp = System.currentTimeMillis();
        }
    }
}
