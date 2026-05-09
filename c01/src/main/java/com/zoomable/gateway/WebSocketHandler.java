package com.zoomable.gateway;

import com.google.gson.Gson;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsConnectContext;
import io.javalin.websocket.WsErrorContext;
import io.javalin.websocket.WsMessageContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class WebSocketHandler {
    private final static Logger logger = LoggerFactory.getLogger(WebSocketHandler.class);
    private final Map<String, WsConnectContext> sessions = new ConcurrentHashMap<>();

    /**
     * Handle new WebSocket connection
     */
    public void handleConnect(WsConnectContext ctx) {
        String sessionId = ctx.getSessionId();
        sessions.putIfAbsent(sessionId, ctx);

        logger.info("WebSocket connected: {} (Total connections: {})",
                sessionId, sessions.size());

        try {
            ctx.send("{\"type\":\"connected\",\"message\":\"Connected to C01 Gateway\"}");
        } catch (Exception e) {
            logger.error("Failed to send welcome message", e);
        }
    }

    /**
     * Handle WebSocket disconnection
     */
    public void handleClose(WsCloseContext ctx) {
        String sessionId = ctx.getSessionId();
        sessions.remove(sessionId);

        logger.info("WebSocket disconnected: {} (Remaining connections: {})",
                sessionId, sessions.size());
    }

    /**
     * Handle WebSocket error
     */
    public void handleError(WsErrorContext ctx) {
        String sessionId = ctx.getSessionId();
        Throwable throwable = ctx.error();

        logger.error("WebSocket error for session {}: {}",
                sessionId, throwable != null ? throwable.getMessage() : "Unknown error");

        sessions.remove(sessionId);
    }

    /**
     * Handle incoming WebSocket message from client
     */
    public void handleMessage(WsMessageContext ctx) {
        String sessionId = ctx.getSessionId();
        String message = ctx.message();

        logger.debug("WebSocket message from {}: {}", sessionId, message);

        // Echo back for testing, or handle specific commands
        try {
            ctx.send("{\"type\":\"echo\",\"message\":\"" + message + "\"}");
        } catch (Exception e) {
            logger.error("Failed to send echo", e);
        }
    }

    /**
     * Broadcast message to all connected clients
     */
    public void broadcast(String messsage) {
        logger.info("Broadcasting to {} clients", sessions.size());

        int successCount = 0, failuresCount = 0;

        for(Map.Entry<String, WsConnectContext> entry: this.sessions.entrySet()) {
            String sessionId = entry.getKey();
            WsConnectContext ctx = entry.getValue();

            try {
                ctx.send(messsage);
                successCount++;
                logger.debug("Sent message to session: {}", sessionId);
            } catch (Exception e) {
                logger.error("Failed to send message to session {}: {}", sessionId, e.getMessage());
                failuresCount++;

                // Remove failed session
                sessions.remove(sessionId);
            }
        }

        logger.info("Broadcast complete: {} successful, {} failed", successCount, failuresCount);
    }
}
