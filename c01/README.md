# C01 - REST API Gateway

The entry point for the distributed image processing system. Handles file uploads, publishes to JMS, and notifies frontend via WebSocket.

---

## Architecture

```
┌──────────────────────────────────────────────┐
│         C01 - REST API Gateway               │
├──────────────────────────────────────────────┤
│                                              │
│  ┌────────────────────────────────────────┐ │
│  │  REST API Server (Port 8080)           │ │
│  │  ┌──────────────────────────────────┐  │ │
│  │  │ POST /api/upload                 │  │ │
│  │  │ GET  /api/status/:jobId          │  │ │
│  │  │ GET  /api/jobs                   │  │ │
│  │  └──────────────────────────────────┘  │ │
│  └────────────────────────────────────────┘ │
│                                              │
│  ┌────────────────────────────────────────┐ │
│  │  WebSocket Server (Port 8081)          │ │
│  │  /ws/notifications                     │ │
│  └────────────────────────────────────────┘ │
│                                              │
│  ┌────────────────────────────────────────┐ │
│  │  JMS Publisher                         │ │
│  │  Topic: image.processing               │ │
│  └────────────────────────────────────────┘ │
│                                              │
│  ┌────────────────────────────────────────┐ │
│  │  JMS Subscriber                        │ │
│  │  Queue: job.completion                 │ │
│  └────────────────────────────────────────┘ │
│                                              │
└──────────────────────────────────────────────┘
```

---

## Components

### 1. **GatewayApplication.java**
Main application class that initializes and coordinates all components.

**Responsibilities:**
- Start REST API server (port 8080)
- Start WebSocket server (port 8081)
- Initialize JMS Publisher and Subscriber
- Coordinate shutdown

### 2. **ImageUploadController.java**
REST API controller for image upload and job management.

**Endpoints:**
- `POST /api/upload` - Upload BMP image with zoom parameters
- `GET /api/status/{jobId}` - Get job status
- `GET /api/jobs` - List recent jobs

**Validations:**
- File type: BMP only
- File size: Max 10 MB
- Operation: ZOOM_IN or ZOOM_OUT
- Percent: 10-500

### 3. **JMSPublisher.java**
Publishes image processing requests to C02 JMS Topic.

**Topic:** `image.processing`

**Message Format:**
```json
{
    "jobId": "uuid",
    "operation": "ZOOM_IN",
    "percent": 150,
    "imageData": "base64-encoded-bytes",
    "timestamp": 1234567890
}
```

### 4. **JMSSubscriber.java**
Listens for job completion notifications from C02 Queue.

**Queue:** `job.completion`

**Expected Message:**
```json
{
    "jobId": "uuid",
    "status": "SUCCESS",
    "imageId": 123,
    "timestamp": 1234567890
}
```

### 5. **WebSocketHandler.java**
Manages WebSocket connections and broadcasts job updates to frontend.

**Features:**
- Connection management
- Broadcast to all clients
- Send to specific session
- Auto-cleanup on error

---

## Configuration

### Ports

- **8080**: REST API
- **8081**: WebSocket
- **61616**: JMS Broker (C02)

### JMS Broker URL

```java
private static final String JMS_BROKER_URL = "tcp://c02:61616";
```

Update if needed in `GatewayApplication.java:17`

---

## Build & Run

### Prerequisites

1. C02 (JMS Broker) must be running
2. Java 17+ installed
3. Maven 3.8+ installed

### Build

```bash
cd c01
mvn clean package
```

### Run

```bash
./start-gateway.sh
```

Or manually:
```bash
java -jar target/gateway-api-1.0.0.jar
```

---

## API Documentation

### Upload Image

**POST** `/api/upload`

**Request:**
```http
Content-Type: multipart/form-data

image: [BMP file]
operation: ZOOM_IN | ZOOM_OUT
percent: 10-500
```

**Response (200 OK):**
```json
{
    "jobId": "550e8400-e29b-41d4-a716-446655440000",
    "status": "PROCESSING",
    "message": "Image uploaded and queued for processing"
}
```

**Error Responses:**
- `400 Bad Request`: Invalid file, parameters, or validation failed
- `500 Internal Server Error`: Server error or JMS publish failed

### Get Job Status

**GET** `/api/status/{jobId}`

**Response (200 OK):**
```json
{
    "jobId": "550e8400-e29b-41d4-a716-446655440000",
    "fileName": "test.bmp",
    "operation": "ZOOM_IN",
    "percent": 150,
    "status": "COMPLETED",
    "timestamp": 1234567890,
    "completedAt": 1234567900,
    "imageId": 123,
    "downloadUrl": "http://c06:3000/images/123"
}
```

**Error (404):**
```json
{
    "error": "Job not found",
    "timestamp": 1234567890
}
```

### List Recent Jobs

**GET** `/api/jobs?limit=10`

**Response:**
```json
{
    "jobs": [
        {
            "jobId": "...",
            "fileName": "test.bmp",
            "operation": "ZOOM_IN",
            "percent": 150,
            "status": "COMPLETED",
            ...
        }
    ],
    "count": 5
}
```

---

## WebSocket Protocol

### Connect

```javascript
const ws = new WebSocket('ws://localhost:8081/ws/notifications');

ws.onopen = () => {
    console.log('Connected to C01 Gateway');
};
```

### Receive Notifications

```javascript
ws.onmessage = (event) => {
    const data = JSON.parse(event.data);

    if (data.type === 'connected') {
        console.log('Connection confirmed');
    } else {
        // Job completion notification
        console.log('Job ' + data.jobId + ' status: ' + data.status);
        if (data.downloadUrl) {
            console.log('Download: ' + data.downloadUrl);
        }
    }
};
```

### Message Format

**Connection confirmation:**
```json
{
    "type": "connected",
    "message": "Connected to C01 Gateway"
}
```

**Job completion:**
```json
{
    "jobId": "550e8400-e29b-41d4-a716-446655440000",
    "status": "SUCCESS",
    "imageId": 123,
    "downloadUrl": "http://c06:3000/images/123",
    "timestamp": 1234567890
}
```

---

## Flow Diagrams

### Upload Flow

```
Frontend
   │
   │ POST /api/upload
   ↓
C01 REST API
   │
   ├─→ Validate (file type, size, params)
   ├─→ Generate jobId
   ├─→ Store job info
   │
   │ Publish to JMS Topic
   ↓
C02 JMS Broker
   │ Topic: image.processing
   ↓
C03 MDB subscribes
   │
   ... processing ...
```

### Completion Flow

```
C03 Orchestrator
   │
   │ Publish to JMS Queue
   ↓
C02 JMS Broker
   │ Queue: job.completion
   ↓
C01 JMS Subscriber
   │
   ├─→ Parse notification
   ├─→ Build download URL
   │
   │ Broadcast via WebSocket
   ↓
Frontend (all connected clients)
```

---

## Testing

### Test REST API

```bash
# Upload image
curl -X POST http://localhost:8080/api/upload \
  -F "image=@test.bmp" \
  -F "operation=ZOOM_IN" \
  -F "percent=150"

# Get status
curl http://localhost:8080/api/status/{jobId}

# List jobs
curl http://localhost:8080/api/jobs
```

### Test WebSocket

```javascript
// In browser console
const ws = new WebSocket('ws://localhost:8081/ws/notifications');
ws.onopen = () => console.log('Connected');
ws.onmessage = (e) => console.log('Received:', e.data);
```

### Test with Frontend

1. Start C01: `./start-gateway.sh`
2. Start Frontend: `cd ../frontend && python3 -m http.server 8000`
3. Open: http://localhost:8000
4. Upload BMP file

---

## Logging

Logs are written to:
- **Console**: Real-time output
- **File**: `logs/gateway.log` (rolling daily, 30 day retention)

Log levels:
- `DEBUG`: Application logs (com.zoomable.gateway)
- `INFO`: Javalin, ActiveMQ
- `INFO`: Root logger

Configure in `src/main/resources/logback.xml`

---

## Troubleshooting

### Issue: JMS connection failed

**Error:** `Failed to connect to tcp://c02:61616`

**Solutions:**
1. Check C02 is running: `docker ps | grep c02`
2. Check port 61616: `docker exec c02 netstat -tuln | grep 61616`
3. Verify network: `docker exec c01 ping c02`
4. Check ActiveMQ logs: `docker exec c02 tail /opt/tomee/logs/catalina.out`

### Issue: WebSocket won't connect

**Solutions:**
1. Verify port 8081 is listening: `netstat -tuln | grep 8081`
2. Check firewall: `sudo ufw status`
3. Test with curl: `curl http://localhost:8081/health`

### Issue: Upload returns 500

**Check:**
1. JMS broker is running
2. C01 logs: `tail -f logs/gateway.log`
3. Disk space: `df -h`

### Issue: No WebSocket notifications

**Check:**
1. JMS Subscriber is connected (check logs)
2. C03 is publishing to `job.completion` queue
3. WebSocket client is connected

---

## Performance Tuning

### JVM Options

```bash
java -Xmx1g \
     -XX:+UseG1GC \
     -XX:MaxGCPauseMillis=200 \
     -jar target/gateway-api-1.0.0.jar
```

### Javalin Thread Pool

Edit `GatewayApplication.java`:
```java
config.jetty.server(() -> {
    Server server = new Server();
    server.setThreadPool(new QueuedThreadPool(200, 8, 60000));
    return server;
});
```

### Connection Pooling

For production, use connection pooling for JMS:
```java
PooledConnectionFactory pooledFactory =
    new PooledConnectionFactory(connectionFactory);
pooledFactory.setMaxConnections(10);
```

---

## Security Considerations

### Production Checklist

- [ ] Enable HTTPS (TLS/SSL)
- [ ] Add authentication (JWT/OAuth)
- [ ] Rate limiting on upload endpoint
- [ ] File content scanning (antivirus)
- [ ] Input sanitization
- [ ] CORS whitelist (remove `anyHost()`)
- [ ] Secure WebSocket (WSS)
- [ ] JMS authentication
- [ ] Monitoring and alerting

### Example CORS Config

```java
config.plugins.enableCors(cors -> {
    cors.add(it -> {
        it.allowHost("https://your-domain.com");
        it.allowCredentials = true;
    });
});
```

---

## Dependencies

- **Javalin 5.6.3**: Web framework
- **ActiveMQ Client 5.18.3**: JMS client
- **Gson 2.10.1**: JSON processing
- **SLF4J + Logback**: Logging

Full list in `pom.xml`

---

## Files Structure

```
c01/
├── pom.xml
├── start-gateway.sh
├── README.md
└── src/main/
    ├── java/com/zoomable/gateway/
    │   ├── GatewayApplication.java      # Main application
    │   ├── ImageUploadController.java   # REST controller
    │   ├── JMSPublisher.java            # Publish to C02
    │   ├── JMSSubscriber.java           # Subscribe from C02
    │   └── WebSocketHandler.java        # WebSocket management
    └── resources/
        └── logback.xml                  # Logging config
```

---

## Next Steps

After starting C01:

1. Test REST API with curl
2. Test WebSocket with browser console
3. Upload test image from frontend
4. Verify message published to C02
5. Wait for completion notification from C03

---

**Status:** ✅ Complete and Ready to Deploy
**Version:** 1.0.0
**Last Updated:** 2025-01-15
