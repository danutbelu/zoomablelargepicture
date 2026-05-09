# C06 - Data Layer Server

Node.js-based data storage and monitoring layer for the Zoomable Image Processing System.

## Overview

C06 is the data persistence and monitoring component that provides:

- **MySQL Database**: BLOB storage for processed images
- **MongoDB Database**: Time-series storage for SNMP metrics
- **REST API**: Image storage and retrieval endpoints
- **SNMP Collector**: System metrics collection from all containers
- **Monitoring Dashboard Data**: Real-time and historical metrics access

## Architecture

```
┌─────────────────────────────────────────┐
│           C06 - Data Layer              │
├─────────────────────────────────────────┤
│                                         │
│  ┌──────────────┐   ┌───────────────┐  │
│  │  Express.js  │   │ SNMP Collector│  │
│  │  REST API    │   │   (cron)      │  │
│  └──────┬───────┘   └───────┬───────┘  │
│         │                   │          │
│  ┌──────▼───────┐   ┌───────▼───────┐  │
│  │    MySQL     │   │   MongoDB     │  │
│  │  (images)    │   │  (metrics)    │  │
│  └──────────────┘   └───────────────┘  │
│                                         │
│  Port 3000  │  Port 3306  │  Port 27017│
└─────────────────────────────────────────┘
```

## Components

### 1. MySQL Database

**Purpose**: Store processed BMP images as BLOBs

**Schema**:
```sql
CREATE TABLE images (
    id INT AUTO_INCREMENT PRIMARY KEY,
    job_id VARCHAR(36) NOT NULL UNIQUE,
    original_name VARCHAR(255),
    operation VARCHAR(20) NOT NULL,
    zoom_percent INT NOT NULL,
    file_size BIGINT NOT NULL,
    processed_data LONGBLOB NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_job_id (job_id),
    INDEX idx_created_at (created_at)
);
```

**Configuration**:
- Host: localhost
- Port: 3306
- Database: `zoomable_images`
- User: `zoomable`
- Password: `zoomable123`

### 2. MongoDB Database

**Purpose**: Store time-series SNMP metrics from all containers

**Schema**:
```javascript
{
    container: String,        // c01, c02, c03, c04, c05
    osName: String,           // Operating system name
    cpuUsage: Number,         // CPU usage percentage (0-100)
    ramUsed: Number,          // RAM used in MB
    ramTotal: Number,         // Total RAM in MB
    ramUsagePercent: Number,  // RAM usage percentage (0-100)
    uptime: Number,           // System uptime in seconds
    timestamp: Date           // Collection timestamp
}
```

**Configuration**:
- Host: localhost
- Port: 27017
- Database: `zoomable_metrics`
- Collection: `snmpmetrics`

### 3. SNMP Collector

**Purpose**: Periodically collect system metrics from containers C01-C05

**Collection Interval**: Every 60 seconds

**Collected Metrics**:
- OS Name and Description
- CPU Usage (from load average)
- Total RAM and Used RAM
- RAM Usage Percentage
- System Uptime

**SNMP OIDs Used**:
```
1.3.6.1.2.1.1.1.0         - System Description
1.3.6.1.2.1.1.3.0         - System Uptime
1.3.6.1.4.1.2021.10.1.3.1 - 1-minute Load Average
1.3.6.1.4.1.2021.4.5.0    - Total RAM (KB)
1.3.6.1.4.1.2021.4.6.0    - Available RAM (KB)
```

## API Endpoints

### Image Storage and Retrieval

#### Store Processed Image
```http
POST /api/images
Content-Type: multipart/form-data

Parameters:
  - image: File (BMP image data)
  - jobId: String (UUID from C01)
  - operation: String (ZOOM_IN or ZOOM_OUT)
  - percent: Number (10-500)
  - originalName: String (optional)

Response:
{
  "success": true,
  "imageId": 123,
  "downloadUrl": "/images/123"
}
```

#### Download Image
```http
GET /images/:imageId

Response:
  Content-Type: image/bmp
  [Binary BMP data]
```

#### List Images
```http
GET /api/images?limit=10&offset=0

Response:
{
  "images": [
    {
      "id": 123,
      "jobId": "uuid",
      "originalName": "test.bmp",
      "operation": "ZOOM_IN",
      "zoomPercent": 150,
      "fileSize": 1234567,
      "createdAt": "2025-12-19T10:30:00.000Z"
    }
  ],
  "total": 100,
  "limit": 10,
  "offset": 0
}
```

### SNMP Metrics

#### Get All Container Metrics
```http
GET /snmp

Response:
{
  "metrics": {
    "c01": {
      "container": "c01",
      "osName": "Linux",
      "cpuUsage": 15.5,
      "ramUsed": 512,
      "ramTotal": 2048,
      "ramUsagePercent": 25.0,
      "uptime": 86400,
      "timestamp": "2025-12-19T10:30:00.000Z"
    },
    // ... c02, c03, c04, c05
  },
  "timestamp": "2025-12-19T10:30:00.000Z"
}
```

#### Get Single Container Metrics
```http
GET /snmp/:container

Example: GET /snmp/c01

Response:
{
  "container": "c01",
  "osName": "Linux",
  "cpuUsage": 15.5,
  "ramUsed": 512,
  "ramTotal": 2048,
  "ramUsagePercent": 25.0,
  "uptime": 86400,
  "timestamp": "2025-12-19T10:30:00.000Z"
}
```

#### Get Historical Metrics
```http
GET /snmp/:container/history?hours=24&limit=100

Example: GET /snmp/c01/history?hours=1

Response:
{
  "container": "c01",
  "timeRange": {
    "start": "2025-12-19T09:30:00.000Z",
    "end": "2025-12-19T10:30:00.000Z",
    "hours": 1
  },
  "metrics": [
    {
      "cpuUsage": 15.5,
      "ramUsagePercent": 25.0,
      "timestamp": "2025-12-19T10:30:00.000Z"
    },
    // ... more data points
  ],
  "count": 60
}
```

### Health Check

```http
GET /health

Response:
{
  "status": "OK",
  "timestamp": "2025-12-19T10:30:00.000Z",
  "uptime": 3600
}
```

## Directory Structure

```
c06/
├── src/
│   ├── db/
│   │   ├── mysql.js           # MySQL connection and operations
│   │   └── mongodb.js         # MongoDB connection and schema
│   ├── routes/
│   │   ├── images.js          # Image API endpoints
│   │   └── snmp.js            # SNMP metrics endpoints
│   ├── services/
│   │   └── snmpCollector.js   # SNMP metrics collector
│   └── server.js              # Main Express application
├── sql/
│   └── schema.sql             # MySQL database schema
├── package.json               # Node.js dependencies
├── .env.example               # Environment variables template
├── .env                       # Environment configuration
├── start-server.sh            # Startup script
└── README.md                  # This file
```

## Configuration

### Environment Variables

Create `.env` file:

```bash
# Server Configuration
PORT=3000
NODE_ENV=production
CORS_ORIGIN=*

# MySQL Configuration
MYSQL_HOST=localhost
MYSQL_PORT=3306
MYSQL_DATABASE=zoomable_images
MYSQL_USER=zoomable
MYSQL_PASSWORD=zoomable123

# MongoDB Configuration
MONGODB_URI=mongodb://localhost:27017/zoomable_metrics

# SNMP Configuration
SNMP_COMMUNITY=public
SNMP_ENABLED=true
```

## Deployment

### Prerequisites

1. Docker container running with network connectivity to C01-C05
2. Node.js 18+ installed (available in `/opt/software`)
3. MySQL 8.0+
4. MongoDB 6.0+
5. SNMP daemon configured on all containers

### Installation Steps

#### 1. Start Container

```bash
# From host machine
./start-up-networked.sh
```

#### 2. Setup Environment

```bash
# Inside C06 container
docker exec -it c06 bash
cd /app
./setup-environment.sh
```

#### 3. Deploy C06

```bash
cd /app/c06
chmod +x start-server.sh
./start-server.sh
```

The startup script will:
1. Install MySQL and MongoDB
2. Configure SNMP daemon
3. Create databases and users
4. Initialize MySQL schema
5. Install Node.js dependencies
6. Start all services
7. Launch the Express server

### Manual Deployment

If you prefer manual deployment:

```bash
# 1. Install dependencies
cd /app/c06
npm install

# 2. Start MySQL
service mysql start
mysql -u root -proot123 < sql/schema.sql

# 3. Start MongoDB
service mongod start

# 4. Start SNMP daemon
service snmpd start

# 5. Start server
node src/server.js
```

## Testing

### Test Image Storage

```bash
# Store an image
curl -X POST http://localhost:3000/api/images \
  -F "image=@test.bmp" \
  -F "jobId=test-123" \
  -F "operation=ZOOM_IN" \
  -F "percent=150"

# Download image
curl http://localhost:3000/images/1 -o downloaded.bmp
```

### Test SNMP Metrics

```bash
# Get all metrics
curl http://localhost:3000/snmp

# Get specific container
curl http://localhost:3000/snmp/c01

# Get history
curl "http://localhost:3000/snmp/c01/history?hours=1"
```

### Verify SNMP Collection

```bash
# Check MongoDB for metrics
mongosh zoomable_metrics --eval "db.snmpmetrics.find().limit(5).pretty()"

# Check logs
tail -f /var/log/c06-server.log
```

## Integration with Other Containers

### C03 → C06 (Image Storage)

C03 sends processed images to C06 after merging top and bottom halves:

```java
// In C03's ImageProcessingMDB.java
String c06Url = "http://c06:3000/api/images";
HttpClient client = HttpClient.newHttpClient();
// ... multipart upload
```

### C01 → C06 (Image Download URL)

C01 receives download URL from C02 completion message:

```json
{
  "jobId": "uuid",
  "status": "SUCCESS",
  "imageId": 123,
  "downloadUrl": "http://c06:3000/images/123"
}
```

### Frontend → C06 (Image Download)

Frontend downloads processed image:

```javascript
const downloadUrl = notification.downloadUrl; // From WebSocket
window.open(downloadUrl, '_blank');
```

### C06 → C01-C05 (SNMP Polling)

C06 periodically queries SNMP on all containers:

```javascript
// Every 60 seconds
const session = snmp.createSession('c01', 'public');
session.get([OIDS...], (error, varbinds) => {
  // Store in MongoDB
});
```

## Troubleshooting

### MySQL Connection Errors

```bash
# Check MySQL status
service mysql status

# Test connection
mysql -u zoomable -pzoomable123 -e "USE zoomable_images; SHOW TABLES;"

# Check logs
tail -f /var/log/mysql/error.log
```

### MongoDB Connection Errors

```bash
# Check MongoDB status
service mongod status

# Test connection
mongosh --eval "db.adminCommand('ping')"

# Check logs
tail -f /var/log/mongodb/mongod.log
```

### SNMP Collection Failures

```bash
# Test SNMP locally
snmpwalk -v2c -c public localhost system

# Test remote container
snmpwalk -v2c -c public c01 system

# Check SNMP daemon
service snmpd status
cat /etc/snmp/snmpd.conf
```

### Server Won't Start

```bash
# Check port availability
netstat -tuln | grep 3000

# Check Node.js version
node --version  # Should be 18+

# Run with verbose logging
NODE_ENV=development node src/server.js
```

## Performance Considerations

### MySQL Optimization

- Images stored as LONGBLOB (max 4GB per image)
- Indexed on `job_id` and `created_at` for fast lookups
- Connection pooling (10 connections)

### MongoDB Optimization

- Indexed on `container` and `timestamp`
- Consider adding TTL index for auto-cleanup:
  ```javascript
  db.snmpmetrics.createIndex(
    { "timestamp": 1 },
    { expireAfterSeconds: 2592000 }  // 30 days
  )
  ```

### SNMP Collection

- 60-second interval (adjustable in `snmpCollector.js`)
- 5-second timeout per container
- Parallel collection from all containers
- Graceful error handling for unreachable containers

## Security Notes

- MySQL credentials should be changed in production
- MongoDB should use authentication in production
- SNMP community string should be changed from 'public'
- CORS should be restricted to specific origins
- Consider using HTTPS for production deployment

## Maintenance

### Database Backup

```bash
# MySQL backup
mysqldump -u zoomable -pzoomable123 zoomable_images > backup.sql

# MongoDB backup
mongodump --db zoomable_metrics --out /backup/mongodb
```

### Log Rotation

```bash
# Configure logrotate for application logs
cat > /etc/logrotate.d/c06 << EOF
/var/log/c06-server.log {
    daily
    rotate 7
    compress
    delaycompress
    notifempty
}
EOF
```

## Version

- **Version**: 1.0.0
- **Node.js**: 18+
- **MySQL**: 8.0+
- **MongoDB**: 6.0+
- **Dependencies**: See `package.json`

## License

Part of the Zoomable Image Processing System educational project.
