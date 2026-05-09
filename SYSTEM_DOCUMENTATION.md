# Zoomable Image Processing System - Complete Documentation

## Table of Contents
1. [System Overview](#system-overview)
2. [Architecture Diagram](#architecture-diagram)
3. [Technology Stack](#technology-stack)
4. [Complete Request Flow](#complete-request-flow)
5. [Component Details](#component-details)
6. [Code Breakdown](#code-breakdown)
7. [Message Formats](#message-formats)
8. [Troubleshooting Guide](#troubleshooting-guide)

---

## System Overview

The Zoomable Image Processing System is a distributed application for processing BMP images using a microservices architecture. It allows users to zoom in or zoom out on images by a specified percentage, with the processing distributed across multiple RMI servers.

### Key Features
- Asynchronous image processing using JMS (Java Message Service)
- Parallel processing using RMI (Remote Method Invocation)
- Real-time progress updates via WebSocket
- Persistent storage in database
- Distributed architecture across 6 Docker containers

---

## Architecture Diagram

```
┌─────────────────────────────────────────────────────────────────────┐
│                         USER BROWSER                                │
│                      (frontend/index.html)                          │
└────────────┬────────────────────────────────────────▲───────────────┘
             │ HTTP Upload                            │ WebSocket
             │ POST /api/upload                       │ ws://localhost:8081
             ▼                                        │
┌─────────────────────────────────────────────────────────────────────┐
│  C01: Gateway (Javalin - Port 8080/8081)                            │
│  - ImageUploadController: Receives HTTP uploads                     │
│  - JMSPublisher: Publishes to JMS topic                             │
│  - handleJobComplete: HTTP callback endpoint (receives from C03)    │
│  - WebSocketHandler: Sends real-time updates                        │
└────────────┬────────────────────────────────────────▲───────────────┘
             │ JMS Publish                            │ HTTP Callback
             │ Topic: "image.processing"              │ POST /api/job-complete
             ▼                                        │
┌─────────────────────────────────────────────────────────────────────┐
│  C02: JMS Broker (TomEE + ActiveMQ - Port 61616)                    │
│  - Topic: image.processing (C01 → C03 communication)                │
└────────────┬────────────────────────────────────────────────────────┘
             │ Message Delivery
             ▼
┌─────────────────────────────────────────────────────────────────────┐
│  C03: Orchestrator (TomEE + EJB MDB - Port 8080)                    │
│  - ImageProcessingMDB: Message-Driven Bean                          │
│    • Receives JMS messages                                          │
│    • Calls RMI servers in parallel                                  │
│    • Stores results in database                                     │
│    • Sends HTTP callback to C01 ───────────────────────────────┐    │
└────────┬──────────────┬────────────────────┬───────────────────┼────┘
         │ RMI Call     │ RMI Call           │ HTTP POST         │
         │ Port 1099    │ Port 1099          │ to C06            │ HTTP POST
         ▼              ▼                    ▼                   ▼ to C01
┌────────────────┐ ┌────────────────┐ ┌─────────────────────────────┐
│  C04: RMI      │ │  C05: RMI      │ │  C06: Database + API        │
│  Top Half      │ │  Bottom Half   │ │  - MySQL (Port 3306)        │
│  Processor     │ │  Processor     │ │  - MongoDB (Port 27017)     │
│  Port 1099     │ │  Port 1100     │ │  - Node.js API (Port 3000)  │
└────────────────┘ └────────────────┘ └─────────────────────────────┘
```

---

## Technology Stack

### C01 - Gateway
- **Framework:** Javalin 5.x
- **Language:** Java 11
- **Components:**
  - Javalin (REST API + WebSocket)
  - ActiveMQ JMS Client (Publisher only)
  - Gson (JSON parsing)
  - HTTP callback endpoint for C03

### C02 - JMS Broker
- **Server:** Apache TomEE 9.0.0-M7 (Plume)
- **Messaging:** Apache ActiveMQ 5.16.x
- **Purpose:** Message broker for asynchronous communication

### C03 - Orchestrator
- **Server:** Apache TomEE 9.0.0-M7 (Plume)
- **Language:** Java 11
- **Components:**
  - Jakarta EE 9.1 (EJB 4.0)
  - Message-Driven Bean (MDB)
  - Apache HttpClient 5 (for REST calls)
  - Java RMI Client
  - org.json (JSON processing)

### C04 & C05 - RMI Processors
- **Technology:** Java RMI (Remote Method Invocation)
- **Language:** Java 11
- **Purpose:** Parallel image processing workers

### C06 - Data Layer
- **Database 1:** MySQL 8.0 (relational storage)
- **Database 2:** MongoDB 5.0 (document storage)
- **API:** Node.js + Express.js
- **Purpose:** Image storage and retrieval

### Frontend
- **Technologies:** HTML5, CSS3, Vanilla JavaScript
- **Communication:** Fetch API, WebSocket API
- **Features:** Drag-and-drop upload, real-time progress tracking

---

## Complete Request Flow

### Phase 1: Upload (C01)

**Step 1:** User selects BMP image in browser
```javascript
// frontend/js/app.js
function handleFileSelect(file) {
    // Validates file type (BMP only)
    // Validates file size (max 10MB)
    currentFile = file;
}
```

**Step 2:** User adjusts zoom percentage and clicks "Process Image"
```javascript
// frontend/js/app.js
async function handleSubmit() {
    const operation = (percent > 100) ? "ZOOM_IN" : "ZOOM_OUT";
    const formData = new FormData();
    formData.append('image', currentFile);
    formData.append('operation', operation);
    formData.append('percent', percent);

    // POST to C01
    const response = await fetch('http://localhost:8080/api/upload', {
        method: 'POST',
        body: formData
    });
}
```

**Step 3:** C01 receives upload
```java
// c01/src/main/java/com/zoomable/gateway/ImageUploadController.java
@PostMapping("/api/upload")
public ResponseEntity<Map<String, Object>> uploadImage(
    @RequestParam("image") MultipartFile imageFile,
    @RequestParam("operation") String operation,
    @RequestParam("percent") int percent) {

    // Generate unique job ID
    String jobId = UUID.randomUUID().toString();

    // Read image bytes
    byte[] imageData = imageFile.getBytes();

    // Create JSON message
    JSONObject message = new JSONObject();
    message.put("jobId", jobId);
    message.put("operation", operation);
    message.put("percent", percent);
    message.put("imageData", Base64.getEncoder().encodeToString(imageData));

    // Publish to JMS topic
    jmsPublisher.publishToTopic("image.processing", message.toString());

    return ResponseEntity.ok(Map.of("jobId", jobId));
}
```

### Phase 2: JMS Publishing (C01 → C02)

**Step 4:** JMSPublisher sends message to ActiveMQ
```java
// c01/src/main/java/com/zoomable/gateway/JMSPublisher.java
public void publishToTopic(String topicName, String messageContent) {
    ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(brokerUrl);
    Connection connection = factory.createConnection();
    Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);

    Topic topic = session.createTopic(topicName);
    MessageProducer producer = session.createProducer(topic);

    TextMessage message = session.createTextMessage(messageContent);
    producer.send(message);

    logger.info("Published to topic: {}", topicName);
}
```

**Step 5:** ActiveMQ on C02 receives and queues message
- Topic: `image.processing`
- Message stored in broker until consumed
- Supports multiple subscribers (pub/sub pattern)

### Phase 3: Message Processing (C03)

**Step 6:** ImageProcessingMDB receives message
```java
// c03/src/main/java/com/zoomable/orchestrator/ImageProcessingMDB.java
@MessageDriven(
    name = "ImageProcessingMDB",
    activationConfig = {
        @ActivationConfigProperty(propertyName = "destinationType",
                                 propertyValue = "jakarta.jms.Topic"),
        @ActivationConfigProperty(propertyName = "destination",
                                 propertyValue = "image.processing")
    }
)
public class ImageProcessingMDB implements MessageListener {

    @Override
    public void onMessage(Message message) {
        TextMessage textMessage = (TextMessage) message;
        String content = textMessage.getText();

        // Parse JSON
        JSONObject json = new JSONObject(content);
        String jobId = json.getString("jobId");
        String operation = json.getString("operation");
        int percent = json.getInt("percent");
        String imageDataBase64 = json.getString("imageData");

        // Decode base64
        byte[] imageData = Base64.getDecoder().decode(imageDataBase64);

        // Process in parallel...
    }
}
```

### Phase 4: Parallel RMI Processing (C03 → C04 + C05)

**Step 7:** Create thread pool for parallel execution
```java
// Inside ImageProcessingMDB.onMessage()
ExecutorService executor = Executors.newFixedThreadPool(2);

// Submit task to C04
Future<byte[]> c04Future = executor.submit(() -> {
    return processWithRMI(
        "c04",                    // hostname
        "TopHalfProcessor",       // RMI service name
        imageData,                // image bytes
        operation,                // ZOOM_IN or ZOOM_OUT
        percent,                  // zoom percentage
        width, height,            // dimensions
        "C04-TOP"                 // label for logging
    );
});

// Submit task to C05
Future<byte[]> c05Future = executor.submit(() -> {
    return processWithRMI(
        "c05",                    // hostname
        "BottomHalfProcessor",    // RMI service name
        imageData,                // image bytes
        operation,                // ZOOM_IN or ZOOM_OUT
        percent,                  // zoom percentage
        width, height,            // dimensions
        "C05-BOTTOM"              // label for logging
    );
});

// Wait for both results (60 second timeout)
byte[] c04Result = c04Future.get(60, TimeUnit.SECONDS);
byte[] c05Result = c05Future.get(60, TimeUnit.SECONDS);
```

**Step 8:** RMI call to C04/C05
```java
private byte[] processWithRMI(String host, String serviceName,
                               byte[] imageData, String operation,
                               int percent, int width, int height,
                               String serverLabel) throws Exception {
    // Get RMI registry on remote host
    Registry registry = LocateRegistry.getRegistry(host, 1099);

    // Lookup remote object
    ImageProcessorRemote processor =
        (ImageProcessorRemote) registry.lookup(serviceName);

    // Health check
    String pingResponse = processor.ping();
    System.out.println(serverLabel + " ping: " + pingResponse);

    // Process image remotely
    byte[] result = processor.processImageRegion(
        imageData,    // image bytes
        operation,    // ZOOM_IN or ZOOM_OUT
        percent,      // zoom percentage
        width,        // image width
        height        // image height
    );

    System.out.println(serverLabel + " processed: " + result.length + " bytes");
    return result;
}
```

**Step 9:** C04 and C05 process image in parallel
```java
// On C04/C05 RMI servers
public class ImageProcessorImpl extends UnicastRemoteObject
                                 implements ImageProcessorRemote {

    @Override
    public byte[] processImageRegion(byte[] imageData, String operation,
                                     int percent, int width, int height) {
        // Apply zoom transformation to image
        // Returns processed image bytes
        return processedImageData;
    }

    @Override
    public String ping() {
        return "PONG from " + serverName;
    }
}
```

### Phase 5: Database Storage (C03 → C06)

**Step 10:** Store processed image in database
```java
// Inside ImageProcessingMDB after RMI processing
byte[] finalImage = c04Result.length > 0 ? c04Result : c05Result;

storeInDatabase(jobId, finalImage, operation, percent);
```

**Step 11:** HTTP POST to C06 API
```java
private void storeInDatabase(String jobId, byte[] imageData,
                              String operation, int percent) throws Exception {

    CloseableHttpClient httpClient = HttpClients.createDefault();
    HttpPost httpPost = new HttpPost("http://c06:3000/api/images");

    // Build multipart form-data
    MultipartEntityBuilder builder = MultipartEntityBuilder.create();
    builder.addBinaryBody("image", imageData,
                         ContentType.APPLICATION_OCTET_STREAM,
                         "processed.bmp");
    builder.addTextBody("jobId", jobId, ContentType.TEXT_PLAIN);
    builder.addTextBody("operation", operation, ContentType.TEXT_PLAIN);
    builder.addTextBody("percent", String.valueOf(percent),
                       ContentType.TEXT_PLAIN);

    httpPost.setEntity(builder.build());

    // Execute request
    CloseableHttpResponse response = httpClient.execute(httpPost);
    int statusCode = response.getCode();
    String responseBody = EntityUtils.toString(response.getEntity());

    if (statusCode >= 200 && statusCode < 300) {
        JSONObject responseJson = new JSONObject(responseBody);
        String imageId = responseJson.getString("imageId");

        // Send completion notification
        sendCompletionNotification(jobId, imageId, operation, percent);
    }
}
```

**Step 12:** C06 Node.js API stores image
```javascript
// C06 Node.js Express API
app.post('/api/images', upload.single('image'), async (req, res) => {
    const { jobId, operation, percent } = req.body;
    const imageBuffer = req.file.buffer;

    // Store in MongoDB
    const imageId = await saveImageToMongoDB(imageBuffer, jobId);

    // Store metadata in MySQL
    await saveMetadataToMySQL(imageId, jobId, operation, percent);

    res.status(201).json({
        success: true,
        imageId: imageId,
        jobId: jobId,
        size: imageBuffer.length,
        downloadUrl: `/images/${imageId}`
    });
});
```

### Phase 6: Completion Notification (C03 → C01 via HTTP Callback)

**Step 13:** Send HTTP callback to C01
```java
// Inside ImageProcessingMDB after successful storage
private void notifyGatewayJobComplete(String jobId, String imageId,
                                       String operation, int percent) {
    try {
        System.out.println("[MDB] → Notifying C01 Gateway about job completion: " + jobId);

        CloseableHttpClient httpClient = HttpClients.createDefault();
        HttpPost httpPost = new HttpPost("http://c01:8080/api/job-complete");
        httpPost.setHeader("Content-Type", "application/json");

        // Build JSON payload
        JSONObject payload = new JSONObject();
        payload.put("jobId", jobId);
        payload.put("imageId", imageId);
        payload.put("operation", operation);
        payload.put("percent", percent);
        payload.put("status", "COMPLETED");
        payload.put("downloadUrl", "http://localhost:3000/images/" + imageId);

        httpPost.setEntity(new StringEntity(
            payload.toString(),
            ContentType.APPLICATION_JSON
        ));

        System.out.println("[MDB] → Sending notification to C01");

        CloseableHttpResponse response = httpClient.execute(httpPost);
        int statusCode = response.getCode();

        if (statusCode >= 200 && statusCode < 300) {
            System.out.println("[MDB] ✓ Successfully notified C01 Gateway");
        } else {
            System.err.println("[MDB] ⚠ C01 callback returned: " + statusCode);
        }
    } catch (Exception e) {
        // Non-fatal: image is already stored
        System.err.println("[MDB] ⚠ Failed to notify C01: " + e.getMessage());
    }
}
```

**Step 14:** C01 receives HTTP callback
```java
// c01/src/main/java/com/zoomable/gateway/ImageUploadController.java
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

        // Update job status
        JobInfo job = jobs.get(jobId);
        if (job != null) {
            job.status = status;
            job.imageId = Integer.parseInt(imageId);
            job.downloadUrl = downloadUrl;
            job.completedAt = System.currentTimeMillis();

            // Broadcast to WebSocket clients
            JsonObject wsMessage = new JsonObject();
            wsMessage.addProperty("type", "job-complete");
            wsMessage.addProperty("jobId", jobId);
            wsMessage.addProperty("imageId", imageId);
            wsMessage.addProperty("status", status);
            wsMessage.addProperty("downloadUrl", downloadUrl);

            webSocketHandler.broadcast(gson.toJson(wsMessage));

            ctx.status(200).json(Map.of("success", true));
        } else {
            ctx.status(404).json(new ErrorResponse("Job not found"));
        }
    } catch (Exception e) {
        logger.error("Error handling job completion callback", e);
        ctx.status(500).json(new ErrorResponse(e.getMessage()));
    }
}
```

### Phase 7: WebSocket Notification (C01 → Browser)

**Step 15:** Broadcast to WebSocket clients
```java
// c01/src/main/java/com/zoomable/gateway/JMSSubscriber.java
private void notifyFrontend(String jobId, String status,
                            Integer imageId, String downloadUrl) {

    JsonObject notification = new JsonObject();
    notification.addProperty("jobId", jobId);
    notification.addProperty("status", status);
    notification.addProperty("imageId", imageId);
    notification.addProperty("downloadUrl", downloadUrl);
    notification.addProperty("timestamp", System.currentTimeMillis());

    // Broadcast to all connected WebSocket clients
    String notificationJson = gson.toJson(notification);
    webSocketHandler.broadcast(notificationJson);
}
```

**Step 16:** Frontend receives WebSocket message
```javascript
// frontend/js/websocket.js
function handleWebSocketMessage(data) {
    console.log('[App] Processing WebSocket message:', data);

    // Check if this is a job completion notification
    if (data.jobId && data.status) {
        handleJobUpdate(data);
    }
}

function handleJobUpdate(update) {
    const currentJobId = document.getElementById('currentJobId')?.textContent;

    // Only process if this is the current job
    if (currentJobId && update.jobId === currentJobId) {
        if (update.status === 'COMPLETED' || update.status === 'SUCCESS') {
            handleJobSuccess(update);  // Show download button
        } else if (update.status === 'FAILED' || update.status === 'ERROR') {
            handleJobFailure(update);
        }
    }
}
```

**Step 17:** Show download button
```javascript
// frontend/js/app.js
function handleJobSuccess(data) {
    console.log('[App] Job completed successfully:', data);

    // Update all steps as completed
    for (let i = 1; i <= 6; i++) {
        updateProgressStep(i, 'completed');
    }

    // Update progress bar to 100%
    updateProgressBar(100, 'Processing complete!');

    // Update badge to COMPLETED
    const badge = document.getElementById('jobBadge');
    badge.textContent = 'COMPLETED';
    badge.className = 'job-badge success';

    // Show download button
    const actionButtons = document.getElementById('actionButtons');
    actionButtons.style.display = 'grid';

    // Store download URL
    const downloadBtn = document.getElementById('downloadBtn');
    if (data.downloadUrl) {
        downloadBtn.dataset.url = data.downloadUrl;
    } else if (data.imageId) {
        downloadBtn.dataset.url = `/api/images/${data.imageId}`;
    }

    // Update job status in localStorage
    updateJobStatus(currentJobId, 'COMPLETED', data.imageId);

    showToast('Image processed successfully!', 'success');
}
```

### Phase 8: Download (User → C06)

**Step 18:** User clicks download button
```javascript
// frontend/js/app.js
function handleDownload() {
    const downloadBtn = document.getElementById('downloadBtn');
    const downloadUrl = downloadBtn.dataset.url;

    // Create temporary link and trigger download
    const link = document.createElement('a');
    link.href = downloadUrl;
    link.download = `processed_${currentFile.name}`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
}
```

**Step 19:** Browser fetches image from C06
```
GET http://c06:3000/images/{imageId}
```

---

## Component Details

### C01: Gateway (Javalin)

#### Files:
- `GatewayApplication.java` - Main Javalin application (REST + WebSocket)
- `ImageUploadController.java` - Upload endpoint + HTTP callback handler
- `JMSPublisher.java` - Publishes messages to JMS topics
- `WebSocketHandler.java` - WebSocket server for real-time updates

#### Purpose:
- Entry point for all client requests
- Converts HTTP requests to JMS messages
- **Receives HTTP callbacks from C03** with job completion status
- Provides real-time updates via WebSocket
- Acts as API gateway to the distributed system

#### Key Endpoints:
- `POST /api/upload` - Receives image uploads from frontend
- `POST /api/job-complete` - **HTTP callback endpoint from C03**
- `GET /api/status/{jobId}` - Job status queries
- `GET /api/jobs` - List recent jobs
- `GET /health` - Health check
- `WS /ws/notifications` - WebSocket connection for real-time updates

### C02: JMS Broker (TomEE + ActiveMQ)

#### Components:
- **ActiveMQ Broker:** Message queue manager
- **Topics:**
  - `image.processing` - For job distribution (C01 → C03)

#### Purpose:
- Decouples C01 from C03
- Ensures message delivery reliability
- Supports publish-subscribe pattern for job distribution
- **Note:** Completion notifications now use HTTP callback (C03 → C01)

#### Benefits:
- **Asynchronous processing:** Client doesn't wait for completion
- **Load balancing:** Multiple MDBs can subscribe to topic
- **Fault tolerance:** Messages persisted until consumed
- **Scalability:** Easy to add more consumers

### C03: Orchestrator (TomEE + EJB MDB)

#### Files:
- `ImageProcessingMDB.java` - Message-Driven Bean
- `pom.xml` - Maven dependencies
- `web.xml` - Resource references for JNDI

#### Key Code Sections:

##### 1. Message-Driven Bean Declaration
```java
@MessageDriven(
    name = "ImageProcessingMDB",
    activationConfig = {
        @ActivationConfigProperty(
            propertyName = "destinationType",
            propertyValue = "jakarta.jms.Topic"
        ),
        @ActivationConfigProperty(
            propertyName = "destination",
            propertyValue = "image.processing"
        ),
        @ActivationConfigProperty(
            propertyName = "acknowledgeMode",
            propertyValue = "Auto-acknowledge"
        )
    }
)
public class ImageProcessingMDB implements MessageListener {
    // ...
}
```

**Explanation:**
- `@MessageDriven` makes this an EJB Message-Driven Bean
- `destinationType = "jakarta.jms.Topic"` subscribes to a topic (pub/sub)
- `destination = "image.processing"` is the topic name
- `acknowledgeMode = "Auto-acknowledge"` automatically acknowledges messages

##### 2. Message Reception
```java
@Override
public void onMessage(Message message) {
    if (!(message instanceof TextMessage)) {
        return;
    }

    TextMessage textMessage = (TextMessage) message;
    String content = textMessage.getText();

    // Parse JSON
    JSONObject json = new JSONObject(content);
    String jobId = json.getString("jobId");
    String operation = json.getString("operation");
    int percent = json.getInt("percent");
    String imageDataBase64 = json.getString("imageData");

    // Decode base64
    byte[] imageData = Base64.getDecoder().decode(imageDataBase64);
}
```

**Explanation:**
- `onMessage()` is called automatically when message arrives
- Message is cast to `TextMessage` (contains JSON string)
- JSON is parsed to extract job parameters
- Base64-encoded image is decoded to bytes

##### 3. Parallel RMI Processing
```java
ExecutorService executor = Executors.newFixedThreadPool(2);

Future<byte[]> c04Future = executor.submit(() -> {
    return processWithRMI("c04", "TopHalfProcessor",
                         imageData, operation, percent,
                         width, height, "C04-TOP");
});

Future<byte[]> c05Future = executor.submit(() -> {
    return processWithRMI("c05", "BottomHalfProcessor",
                         imageData, operation, percent,
                         width, height, "C05-BOTTOM");
});

byte[] c04Result = c04Future.get(60, TimeUnit.SECONDS);
byte[] c05Result = c05Future.get(60, TimeUnit.SECONDS);

executor.shutdown();
```

**Explanation:**
- `Executors.newFixedThreadPool(2)` creates thread pool with 2 threads
- `executor.submit()` submits tasks for parallel execution
- `Future<byte[]>` represents result that will be available later
- `.get(60, TimeUnit.SECONDS)` waits max 60 seconds for result
- Both RMI calls execute simultaneously (parallel processing)

##### 4. RMI Client Code
```java
private byte[] processWithRMI(String host, String serviceName,
                               byte[] imageData, String operation,
                               int percent, int width, int height,
                               String serverLabel) throws Exception {

    // Get RMI registry on remote host:port
    Registry registry = LocateRegistry.getRegistry(host, 1099);

    // Lookup remote object by name
    ImageProcessorRemote processor =
        (ImageProcessorRemote) registry.lookup(serviceName);

    // Health check (verifies connection)
    String pingResponse = processor.ping();

    // Get server info
    String serverInfo = processor.getServerInfo();

    // Call remote method (executes on C04/C05)
    byte[] result = processor.processImageRegion(
        imageData, operation, percent, width, height
    );

    return result;
}
```

**Explanation:**
- `LocateRegistry.getRegistry(host, 1099)` connects to RMI registry
- `registry.lookup(serviceName)` finds remote object by name
- `processor.ping()` calls remote method (health check)
- `processor.processImageRegion()` calls remote image processing
- All method calls are executed on remote server (C04 or C05)

##### 5. Database Storage (HTTP POST)
```java
private void storeInDatabase(String jobId, byte[] imageData,
                              String operation, int percent) throws Exception {

    CloseableHttpClient httpClient = HttpClients.createDefault();
    HttpPost httpPost = new HttpPost("http://c06:3000/api/images");

    // Build multipart/form-data request
    MultipartEntityBuilder builder = MultipartEntityBuilder.create();
    builder.addBinaryBody("image", imageData,
                         ContentType.APPLICATION_OCTET_STREAM,
                         "processed.bmp");
    builder.addTextBody("jobId", jobId, ContentType.TEXT_PLAIN);
    builder.addTextBody("operation", operation, ContentType.TEXT_PLAIN);
    builder.addTextBody("percent", String.valueOf(percent),
                       ContentType.TEXT_PLAIN);

    httpPost.setEntity(builder.build());

    CloseableHttpResponse response = httpClient.execute(httpPost);
    int statusCode = response.getCode();
    String responseBody = EntityUtils.toString(response.getEntity());

    if (statusCode >= 200 && statusCode < 300) {
        JSONObject responseJson = new JSONObject(responseBody);
        String imageId = responseJson.getString("imageId");

        sendCompletionNotification(jobId, imageId, operation, percent);
    }
}
```

**Explanation:**
- `HttpClients.createDefault()` creates HTTP client
- `MultipartEntityBuilder` creates multipart form-data (for file upload)
- `addBinaryBody("image", imageData)` adds image file
- `addTextBody()` adds metadata fields
- `httpClient.execute(httpPost)` sends POST request to C06
- Response parsed to get `imageId` from database

##### 6. JNDI Resource Lookup
```java
private void sendCompletionNotification(String jobId, String imageId,
                                        String operation, int percent) {

    // Create completion message
    JSONObject completionMsg = new JSONObject();
    completionMsg.put("jobId", jobId);
    completionMsg.put("imageId", imageId);
    completionMsg.put("operation", operation);
    completionMsg.put("percent", percent);
    completionMsg.put("status", "COMPLETED");  // MUST be uppercase!
    completionMsg.put("timestamp", System.currentTimeMillis());
    completionMsg.put("downloadUrl", "/api/images/" + imageId);

    // Lookup JMS resources via JNDI
    Context ctx = new InitialContext();
    ConnectionFactory connectionFactory = (ConnectionFactory)
        ctx.lookup("openejb:Resource/RemoteJmsConnectionFactory");
    Queue completionQueue = (Queue)
        ctx.lookup("openejb:Resource/JobCompletionQueue");

    // Create JMS context and send message
    JMSContext context = connectionFactory.createContext();
    JMSProducer producer = context.createProducer();
    TextMessage message = context.createTextMessage(completionMsg.toString());
    producer.send(completionQueue, message);
}
```

**Explanation:**
- `InitialContext()` creates JNDI context for lookups
- `ctx.lookup("openejb:Resource/...")` looks up JMS resources
- `connectionFactory.createContext()` creates JMS session
- `createTextMessage()` creates text message with JSON
- `producer.send(completionQueue, message)` sends to queue
- **CRITICAL:** `status` must be "COMPLETED" (uppercase) for frontend

#### Purpose:
- Orchestrates entire image processing workflow
- Calls multiple services (RMI servers, database, JMS)
- Handles errors and retries
- Ensures transactional consistency

### C04 & C05: RMI Processors

#### RMI Interface:
```java
public interface ImageProcessorRemote extends Remote {
    byte[] processImageRegion(byte[] imageData, String operation,
                              int percent, int width, int height)
        throws RemoteException;

    String ping() throws RemoteException;

    String getServerInfo() throws RemoteException;
}
```

#### RMI Implementation:
```java
public class ImageProcessorImpl extends UnicastRemoteObject
                                 implements ImageProcessorRemote {

    private String serverName;

    public ImageProcessorImpl(String serverName) throws RemoteException {
        super();
        this.serverName = serverName;
    }

    @Override
    public byte[] processImageRegion(byte[] imageData, String operation,
                                     int percent, int width, int height) {
        // Apply zoom transformation
        // Returns processed image bytes
    }

    @Override
    public String ping() throws RemoteException {
        return "PONG from " + serverName;
    }

    @Override
    public String getServerInfo() throws RemoteException {
        return serverName + " v1.0";
    }
}
```

#### RMI Server Startup:
```java
public class ImageProcessorServer {
    public static void main(String[] args) throws Exception {
        String serviceName = args[0];  // "TopHalfProcessor" or "BottomHalfProcessor"

        // Create RMI registry on port 1099
        Registry registry = LocateRegistry.createRegistry(1099);

        // Create remote object
        ImageProcessorRemote processor = new ImageProcessorImpl(serviceName);

        // Bind to registry
        registry.rebind(serviceName, processor);

        System.out.println(serviceName + " ready on port 1099");
    }
}
```

**Explanation:**
- `extends UnicastRemoteObject` makes class remotely accessible
- `implements ImageProcessorRemote` defines remote contract
- `LocateRegistry.createRegistry(1099)` creates RMI registry
- `registry.rebind(serviceName, processor)` publishes service
- Clients can now call methods remotely

#### Purpose:
- Perform actual image processing
- Distributed workload (C04 handles top half, C05 handles bottom half)
- Scalable architecture (can add more processors)

### C06: Database + API (Node.js)

#### API Endpoint:
```javascript
const express = require('express');
const multer = require('multer');
const upload = multer({ storage: multer.memoryStorage() });

app.post('/api/images', upload.single('image'), async (req, res) => {
    try {
        const { jobId, operation, percent } = req.body;
        const imageBuffer = req.file.buffer;

        // Store image in MongoDB (GridFS for large files)
        const imageId = await storeImageInMongoDB(imageBuffer, jobId);

        // Store metadata in MySQL
        await storeMetadataInMySQL({
            imageId: imageId,
            jobId: jobId,
            operation: operation,
            percent: parseInt(percent),
            size: imageBuffer.length,
            createdAt: new Date()
        });

        res.status(201).json({
            success: true,
            imageId: imageId,
            jobId: jobId,
            size: imageBuffer.length,
            downloadUrl: `/images/${imageId}`
        });
    } catch (error) {
        console.error('Error storing image:', error);
        res.status(500).json({ error: error.message });
    }
});

app.get('/images/:imageId', async (req, res) => {
    const imageId = req.params.imageId;

    // Fetch from MongoDB
    const imageBuffer = await getImageFromMongoDB(imageId);

    res.set('Content-Type', 'image/bmp');
    res.set('Content-Disposition', `attachment; filename="processed_${imageId}.bmp"`);
    res.send(imageBuffer);
});
```

**Explanation:**
- `multer` middleware parses multipart/form-data uploads
- `upload.single('image')` extracts file from request
- Image stored in MongoDB (good for binary data)
- Metadata stored in MySQL (good for querying)
- Returns `imageId` for later retrieval

#### Purpose:
- Persist processed images
- Provide download endpoint
- Dual database approach (MongoDB for files, MySQL for metadata)

### Frontend (HTML/CSS/JavaScript)

#### File Structure:
```
frontend/
├── index.html          # Main HTML page
├── css/
│   └── style.css      # Styling
└── js/
    ├── config.js      # Configuration (URLs, constants)
    ├── app.js         # Main application logic
    └── websocket.js   # WebSocket client
```

#### Key JavaScript Functions:

##### 1. WebSocket Connection
```javascript
// frontend/js/websocket.js
class WebSocketClient {
    constructor(url) {
        this.url = url;
        this.ws = null;
    }

    connect() {
        this.ws = new WebSocket(this.url);

        this.ws.addEventListener('open', (event) => {
            console.log('[WebSocket] Connected');
        });

        this.ws.addEventListener('message', (event) => {
            const data = JSON.parse(event.data);
            this.trigger('message', data);
        });
    }

    on(event, callback) {
        if (this.eventHandlers[event]) {
            this.eventHandlers[event].push(callback);
        }
    }
}

// Initialize
function initWebSocket() {
    wsClient = new WebSocketClient('ws://localhost:8081');

    wsClient.on('message', (data) => {
        handleWebSocketMessage(data);
    });

    wsClient.connect();
}
```

##### 2. Job Completion Handler
```javascript
// frontend/js/websocket.js
function handleJobUpdate(update) {
    const currentJobId = document.getElementById('currentJobId')?.textContent;

    if (currentJobId && update.jobId === currentJobId) {
        if (update.status === 'COMPLETED' || update.status === 'SUCCESS') {
            handleJobSuccess(update);
        } else if (update.status === 'FAILED') {
            handleJobFailure(update);
        }
    }
}
```

**Why Uppercase Matters:**
```javascript
// This is a case-sensitive comparison!
if (update.status === 'COMPLETED' || update.status === 'SUCCESS') {
    // This only executes if status is EXACTLY "COMPLETED" or "SUCCESS"
    // "completed" (lowercase) will NOT match!
    handleJobSuccess(update);
}
```

This is why changing the status from `"completed"` to `"COMPLETED"` in C03 was critical for the fix.

---

## Message Formats

### 1. Upload Message (C01 → C02)
**Topic:** `image.processing`

```json
{
  "jobId": "769781af-915a-452e-a4e4-54bc230190b1",
  "operation": "ZOOM_IN",
  "percent": 130,
  "imageData": "Qk1GAAAAA...Base64EncodedImageData..."
}
```

### 2. HTTP Callback (C03 → C01)
**Endpoint:** `POST http://c01:8080/api/job-complete`
**Content-Type:** `application/json`

```json
{
  "jobId": "769781af-915a-452e-a4e4-54bc230190b1",
  "imageId": "1",
  "operation": "ZOOM_IN",
  "percent": 130,
  "status": "COMPLETED",
  "downloadUrl": "http://localhost:3000/images/1"
}
```

**Critical Fields:**
- `status` **MUST** be `"COMPLETED"` (uppercase) for frontend to recognize
- `imageId` is database ID for retrieval
- `downloadUrl` is complete URL for download

**Response:**
```json
{
  "success": true,
  "message": "Job status updated"
}
```

### 3. WebSocket Message (C01 → Browser)
**Protocol:** WebSocket (`ws://localhost:8081/ws/notifications`)

```json
{
  "type": "job-complete",
  "jobId": "769781af-915a-452e-a4e4-54bc230190b1",
  "imageId": "1",
  "status": "COMPLETED",
  "downloadUrl": "http://localhost:3000/images/1"
}
```

**Fields:**
- `type` - Message type ("job-complete")
- `status` - Must be "COMPLETED" for success
- `downloadUrl` - Complete URL for downloading processed image

### 4. Database Storage Request (C03 → C06)
**Method:** `POST http://c06:3000/api/images`
**Content-Type:** `multipart/form-data`

```
------WebKitFormBoundary
Content-Disposition: form-data; name="image"; filename="processed.bmp"
Content-Type: application/octet-stream

<binary image data>
------WebKitFormBoundary
Content-Disposition: form-data; name="jobId"

769781af-915a-452e-a4e4-54bc230190b1
------WebKitFormBoundary
Content-Disposition: form-data; name="operation"

ZOOM_IN
------WebKitFormBoundary
Content-Disposition: form-data; name="percent"

130
------WebKitFormBoundary--
```

### 5. Database Storage Response (C06 → C03)
```json
{
  "success": true,
  "imageId": "1",
  "jobId": "769781af-915a-452e-a4e4-54bc230190b1",
  "size": 261546,
  "downloadUrl": "/images/1"
}
```

---

## Troubleshooting Guide

### The Critical Fix: Status Case Sensitivity

**Problem:** Frontend never showed download button after processing completed.

**Root Cause:** Status string mismatch
- C03 sent: `"status": "completed"` (lowercase)
- Frontend expected: `"status": "COMPLETED"` (uppercase)

**JavaScript String Comparison:**
```javascript
// This is case-sensitive!
"completed" === "COMPLETED"  // false ❌
"COMPLETED" === "COMPLETED"  // true ✅

// Frontend code
if (update.status === 'COMPLETED' || update.status === 'SUCCESS') {
    handleJobSuccess(update);  // Only runs if UPPERCASE
}
```

**The Fix:**
```java
// Before (WRONG):
completionMsg.put("status", "completed");

// After (CORRECT):
completionMsg.put("status", "COMPLETED");
```

**File:** `c03/src/main/java/com/zoomable/orchestrator/ImageProcessingMDB.java:262`

### Common Issues

#### 1. JNDI Lookup Failure
**Error:** `Cannot invoke "jakarta.jms.ConnectionFactory.createContext()" because "this.connectionFactory" is null`

**Cause:** `@Resource` injection doesn't work in MDB context

**Solution:** Use programmatic JNDI lookup
```java
// DON'T use @Resource injection:
@Resource(lookup = "RemoteJmsConnectionFactory")
private ConnectionFactory connectionFactory;  // This is NULL!

// DO use InitialContext lookup:
Context ctx = new InitialContext();
ConnectionFactory connectionFactory = (ConnectionFactory)
    ctx.lookup("openejb:Resource/RemoteJmsConnectionFactory");
```

#### 2. RMI Service Not Found
**Error:** `java.rmi.NotBoundException: TopHalfProcessor not bound`

**Cause:** Service name mismatch

**Check:**
- C04 binds as: `registry.rebind("TopHalfProcessor", processor);`
- C03 looks up: `registry.lookup("TopHalfProcessor");`
- Names must match EXACTLY (case-sensitive)

#### 3. WebSocket Not Connecting
**Error:** Browser console shows `WebSocket connection failed`

**Check:**
1. C01 WebSocket server running on port 8081
2. Browser connecting to correct URL: `ws://localhost:8081`
3. No firewall blocking port 8081

#### 4. Database Storage Fails
**Error:** `HTTP 500: Cannot store image`

**Check:**
1. C06 Node.js API running on port 3000
2. MongoDB running on port 27017
3. MySQL running on port 3306
4. Network connectivity between C03 and C06

### Verification Commands

```bash
# Check if all containers are running
docker ps | grep -E "c01|c02|c03|c04|c05|c06"

# Check if services are listening on ports
docker exec c01 netstat -tuln | grep 8080  # REST API
docker exec c01 netstat -tuln | grep 8081  # WebSocket
docker exec c02 netstat -tuln | grep 61616  # ActiveMQ
docker exec c03 netstat -tuln | grep 8080  # TomEE
docker exec c04 netstat -tuln | grep 1099  # RMI
docker exec c05 netstat -tuln | grep 1099  # RMI
docker exec c06 netstat -tuln | grep 3000  # Node.js API
docker exec c06 netstat -tuln | grep 3306  # MySQL
docker exec c06 netstat -tuln | grep 27017  # MongoDB

# Check logs
docker logs c01 | tail -50
docker logs c03 | tail -50
docker exec c03 tail -50 /tmp/tomee.log

# Test health endpoints
curl http://localhost:8080/api/health
curl http://localhost:3000/api/health
```

---

## Performance Considerations

### Parallel Processing
- C04 and C05 process simultaneously
- Total time ≈ max(C04_time, C05_time) instead of C04_time + C05_time
- With 2 processors: ~2x speedup
- Scalable: add more RMI servers for more parallelism

### Asynchronous Communication
- Client receives immediate response (jobId)
- Doesn't wait for processing to complete
- Better user experience
- Server can handle more concurrent requests

### Message Queue Benefits
- Decouples components
- Load balancing across multiple MDBs
- Fault tolerance (messages persist)
- Can handle traffic spikes

---

## Security Considerations

### Input Validation
- File type validation (BMP only)
- File size limit (10MB max)
- Zoom percentage validation (10% - 500%)

### Network Security
- All services run in Docker network
- Only C01 exposes ports to host
- Internal services (C02-C06) not directly accessible

### Data Security
- No authentication (demo system)
- Production should add:
  - JWT authentication
  - HTTPS/TLS
  - Database encryption
  - Input sanitization

---

## Deployment

### Starting the System
```bash
# Start all containers
./start-up-networked.sh

# Start all services
./start-all-services.sh

# Or start individually:
docker exec -d c04 bash -c "cd /app && ./start-rmi-server.sh TopHalfProcessor"
docker exec -d c05 bash -c "cd /app && ./start-rmi-server.sh BottomHalfProcessor"
docker exec -d c06 bash -c "cd /app && ./start-databases-and-api.sh"
docker exec -d c02 bash -c "cd /app && ./start-activemq.sh"
docker exec -d c03 bash -c "export JAVA_HOME=/opt/software/jdk-17.0.2 && /opt/software/apache-tomee-plume-9.0.0-M7/bin/catalina.sh run"
docker exec -d c01 bash -c "cd /app && ./start-gateway.sh"
```

### Stopping the System
```bash
./stop-all-services.sh
```

### Building Components
```bash
# Build C01 Gateway
cd c01 && mvn clean package

# Build C03 Orchestrator
cd c03 && mvn clean package

# Build C04/C05 RMI Servers
cd c04 && mvn clean package
cd c05 && mvn clean package
```

---

## Conclusion

This distributed image processing system demonstrates:

1. **Microservices Architecture:** Each component has single responsibility
2. **Asynchronous Communication:** JMS for decoupled messaging
3. **Parallel Processing:** RMI for distributed computation
4. **Real-time Updates:** WebSocket for live notifications
5. **Polyglot Persistence:** MongoDB for files, MySQL for metadata
6. **Event-Driven Design:** Messages trigger workflows

**Key Takeaways:**
- Message-Driven Beans simplify JMS consumption
- RMI enables distributed computing in Java
- Thread pools enable parallel execution
- WebSocket provides real-time bidirectional communication
- Case sensitivity matters in string comparisons!
- JNDI lookup is more reliable than @Resource injection in some contexts

The system successfully processes BMP images through a distributed pipeline, providing users with immediate feedback and asynchronous result delivery.
