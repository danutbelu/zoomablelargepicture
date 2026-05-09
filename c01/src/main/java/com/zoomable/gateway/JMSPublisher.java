package com.zoomable.gateway;

import com.google.gson.JsonObject;
import org.apache.activemq.ActiveMQConnectionFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jms.*;
import java.util.Base64;

/**
 * JMS Publisher that sends image processing requests to C02 Topic
 */
public class JMSPublisher {

    private static final Logger logger = LoggerFactory.getLogger(JMSPublisher.class);

    private static final String TOPIC_NAME = "image.processing";

    private final String brokerUrl;
    private Connection connection;
    private Session session;
    private MessageProducer producer;
    private Topic topic;

    public JMSPublisher(String brokerUrl) {
        this.brokerUrl = brokerUrl;
    }

    /**
     * Connect to JMS broker and create producer
     */
    public void connect() throws JMSException {
        logger.info("Connecting to JMS broker: {}", brokerUrl);

        // Create connection factory
        ActiveMQConnectionFactory connectionFactory = new ActiveMQConnectionFactory(brokerUrl);
        connectionFactory.setTrustAllPackages(true);

        // Create connection
        connection = connectionFactory.createConnection();
        connection.start();

        // Create session
        session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);

        // Create topic
        topic = session.createTopic(TOPIC_NAME);

        // Create producer
        producer = session.createProducer(topic);
        producer.setDeliveryMode(DeliveryMode.PERSISTENT);

        logger.info("JMS Publisher connected to topic: {}", TOPIC_NAME);
    }

    /**
     * Publish image processing request to topic
     *
     * @param jobId Job identifier
     * @param imageData Raw image bytes
     * @param operation ZOOM_IN or ZOOM_OUT
     * @param percent Zoom percentage
     * @return true if published successfully
     */
    public boolean publishImageProcessingRequest(String jobId, byte[] imageData,
                                                 String operation, int percent) {
        try {
            logger.info("Publishing job {} to topic: operation={}, percent={}, size={}",
                       jobId, operation, percent, imageData.length);

            // Encode image data to Base64
            String imageDataBase64 = Base64.getEncoder().encodeToString(imageData);

            // Create JSON message
            JsonObject message = new JsonObject();
            message.addProperty("jobId", jobId);
            message.addProperty("operation", operation);
            message.addProperty("percent", percent);
            message.addProperty("imageData", imageDataBase64);
            message.addProperty("timestamp", System.currentTimeMillis());

            // Create JMS text message
            TextMessage jmsMessage = session.createTextMessage(message.toString());

            // Set properties for filtering if needed
            jmsMessage.setStringProperty("jobId", jobId);
            jmsMessage.setStringProperty("operation", operation);

            // Send message
            producer.send(jmsMessage);

            logger.info("Successfully published job {} to topic", jobId);
			
            return true;

        } catch (Exception e) {
            logger.error("Failed to publish message for job {}", jobId, e);
			
            return false;
        }
    }

    /**
     * Close JMS resources
     */
    public void close() {
        try {
            if (producer != null) {
                producer.close();
            }
			
            if (session != null) {
                session.close();
            }
			
            if (connection != null) {
                connection.close();
            }
			
            logger.info("JMS Publisher closed");
        } catch (Exception e) {
            logger.error("Error closing JMS Publisher", e);
        }
    }
}
