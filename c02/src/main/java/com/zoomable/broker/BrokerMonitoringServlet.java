package com.zoomable.broker;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.management.*;
import javax.management.remote.JMXConnector;
import javax.management.remote.JMXConnectorFactory;
import javax.management.remote.JMXServiceURL;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Jakarta EE Servlet for monitoring ActiveMQ JMS Broker
 * Provides REST API endpoints to view broker statistics using JMX
 */
@WebServlet(name = "BrokerMonitoringServlet", urlPatterns = {"/api/broker/*"})
public class BrokerMonitoringServlet extends HttpServlet {

    private static final Logger logger = LoggerFactory.getLogger(BrokerMonitoringServlet.class);
    private final Gson gson = new Gson();
    private MBeanServer mBeanServer;

    @Override
    public void init() throws ServletException {
        super.init();
        logger.info("Initializing Broker Monitoring Servlet");

        // Get platform MBean server for JMX monitoring
        mBeanServer = ManagementFactory.getPlatformMBeanServer();

        logger.info("✓ Broker Monitoring Servlet initialized");
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        // Enable CORS
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.setHeader("Access-Control-Allow-Methods", "GET, OPTIONS");
        response.setHeader("Access-Control-Allow-Headers", "Content-Type");
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        String pathInfo = request.getPathInfo();

        try {
            if (pathInfo == null || pathInfo.equals("/") || pathInfo.equals("/status")) {
                // Get overall broker status
                handleBrokerStatus(response);
            } else if (pathInfo.equals("/topics")) {
                // Get topic statistics
                handleTopicStats(response);
            } else if (pathInfo.equals("/queues")) {
                // Get queue statistics
                handleQueueStats(response);
            } else if (pathInfo.equals("/connections")) {
                // Get connection statistics
                handleConnectionStats(response);
            } else {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                JsonObject error = new JsonObject();
                error.addProperty("error", "Endpoint not found");
                response.getWriter().write(gson.toJson(error));
            }
        } catch (Exception e) {
            logger.error("Error processing request", e);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            JsonObject error = new JsonObject();
            error.addProperty("error", e.getMessage());
            response.getWriter().write(gson.toJson(error));
        }
    }

    /**
     * Get overall broker status
     */
    private void handleBrokerStatus(HttpServletResponse response) throws Exception {
        JsonObject status = new JsonObject();

        try {
            // Query broker MBean
            ObjectName brokerName = new ObjectName("org.apache.activemq:type=Broker,brokerName=*");
            Set<ObjectName> brokers = mBeanServer.queryNames(brokerName, null);

            if (!brokers.isEmpty()) {
                ObjectName broker = brokers.iterator().next();

                status.addProperty("brokerName", (String) mBeanServer.getAttribute(broker, "BrokerName"));
                status.addProperty("brokerId", (String) mBeanServer.getAttribute(broker, "BrokerId"));
                status.addProperty("brokerVersion", (String) mBeanServer.getAttribute(broker, "BrokerVersion"));
                status.addProperty("uptime", (String) mBeanServer.getAttribute(broker, "Uptime"));
                status.addProperty("totalConnections", (Integer) mBeanServer.getAttribute(broker, "TotalConnectionsCount"));
                status.addProperty("totalEnqueues", (Long) mBeanServer.getAttribute(broker, "TotalEnqueueCount"));
                status.addProperty("totalDequeues", (Long) mBeanServer.getAttribute(broker, "TotalDequeueCount"));
                status.addProperty("totalMessages", (Long) mBeanServer.getAttribute(broker, "TotalMessageCount"));
                status.addProperty("memoryUsage", (Integer) mBeanServer.getAttribute(broker, "MemoryPercentUsage"));
                status.addProperty("storeUsage", (Integer) mBeanServer.getAttribute(broker, "StorePercentUsage"));
                status.addProperty("status", "RUNNING");
            } else {
                status.addProperty("status", "NOT_AVAILABLE");
                status.addProperty("error", "ActiveMQ broker not found via JMX");
            }
        } catch (InstanceNotFoundException e) {
            // Broker not available yet (starting up)
            status.addProperty("status", "STARTING");
            status.addProperty("message", "Broker is starting up");
        }

        response.setStatus(HttpServletResponse.SC_OK);
        response.getWriter().write(gson.toJson(status));
    }

    /**
     * Get topic statistics
     */
    private void handleTopicStats(HttpServletResponse response) throws Exception {
        List<JsonObject> topics = new ArrayList<>();

        try {
            ObjectName topicQuery = new ObjectName("org.apache.activemq:type=Broker,brokerName=*,destinationType=Topic,destinationName=*");
            Set<ObjectName> topicNames = mBeanServer.queryNames(topicQuery, null);

            for (ObjectName topicName : topicNames) {
                JsonObject topic = new JsonObject();
                topic.addProperty("name", (String) mBeanServer.getAttribute(topicName, "Name"));
                topic.addProperty("enqueueCount", (Long) mBeanServer.getAttribute(topicName, "EnqueueCount"));
                topic.addProperty("dequeueCount", (Long) mBeanServer.getAttribute(topicName, "DequeueCount"));
                topic.addProperty("consumerCount", (Long) mBeanServer.getAttribute(topicName, "ConsumerCount"));
                topic.addProperty("producerCount", (Long) mBeanServer.getAttribute(topicName, "ProducerCount"));
                topic.addProperty("queueSize", (Long) mBeanServer.getAttribute(topicName, "QueueSize"));
                topic.addProperty("memoryUsage", (Integer) mBeanServer.getAttribute(topicName, "MemoryPercentUsage"));
                topics.add(topic);
            }
        } catch (InstanceNotFoundException e) {
            logger.warn("Topics not available yet");
        }

        JsonObject result = new JsonObject();
        result.addProperty("count", topics.size());
        result.add("topics", gson.toJsonTree(topics));

        response.setStatus(HttpServletResponse.SC_OK);
        response.getWriter().write(gson.toJson(result));
    }

    /**
     * Get queue statistics
     */
    private void handleQueueStats(HttpServletResponse response) throws Exception {
        List<JsonObject> queues = new ArrayList<>();

        try {
            ObjectName queueQuery = new ObjectName("org.apache.activemq:type=Broker,brokerName=*,destinationType=Queue,destinationName=*");
            Set<ObjectName> queueNames = mBeanServer.queryNames(queueQuery, null);

            for (ObjectName queueName : queueNames) {
                JsonObject queue = new JsonObject();
                queue.addProperty("name", (String) mBeanServer.getAttribute(queueName, "Name"));
                queue.addProperty("enqueueCount", (Long) mBeanServer.getAttribute(queueName, "EnqueueCount"));
                queue.addProperty("dequeueCount", (Long) mBeanServer.getAttribute(queueName, "DequeueCount"));
                queue.addProperty("consumerCount", (Long) mBeanServer.getAttribute(queueName, "ConsumerCount"));
                queue.addProperty("producerCount", (Long) mBeanServer.getAttribute(queueName, "ProducerCount"));
                queue.addProperty("queueSize", (Long) mBeanServer.getAttribute(queueName, "QueueSize"));
                queue.addProperty("memoryUsage", (Integer) mBeanServer.getAttribute(queueName, "MemoryPercentUsage"));
                queues.add(queue);
            }
        } catch (InstanceNotFoundException e) {
            logger.warn("Queues not available yet");
        }

        JsonObject result = new JsonObject();
        result.addProperty("count", queues.size());
        result.add("queues", gson.toJsonTree(queues));

        response.setStatus(HttpServletResponse.SC_OK);
        response.getWriter().write(gson.toJson(result));
    }

    /**
     * Get connection statistics
     */
    private void handleConnectionStats(HttpServletResponse response) throws Exception {
        List<JsonObject> connections = new ArrayList<>();

        try {
            ObjectName connQuery = new ObjectName("org.apache.activemq:type=Broker,brokerName=*,connector=clientConnectors,connectorName=*,connectionViewType=clientId,connectionName=*");
            Set<ObjectName> connNames = mBeanServer.queryNames(connQuery, null);

            for (ObjectName connName : connNames) {
                JsonObject conn = new JsonObject();
                conn.addProperty("clientId", (String) mBeanServer.getAttribute(connName, "ClientId"));
                conn.addProperty("active", (Boolean) mBeanServer.getAttribute(connName, "Active"));
                conn.addProperty("slow", (Boolean) mBeanServer.getAttribute(connName, "Slow"));
                conn.addProperty("blocked", (Boolean) mBeanServer.getAttribute(connName, "Blocked"));
                connections.add(conn);
            }
        } catch (InstanceNotFoundException e) {
            logger.warn("Connections not available yet");
        }

        JsonObject result = new JsonObject();
        result.addProperty("count", connections.size());
        result.add("connections", gson.toJsonTree(connections));

        response.setStatus(HttpServletResponse.SC_OK);
        response.getWriter().write(gson.toJson(result));
    }

    @Override
    protected void doOptions(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        // Handle CORS preflight
        response.setHeader("Access-Control-Allow-Origin", "*");
        response.setHeader("Access-Control-Allow-Methods", "GET, OPTIONS");
        response.setHeader("Access-Control-Allow-Headers", "Content-Type");
        response.setStatus(HttpServletResponse.SC_OK);
    }
}
