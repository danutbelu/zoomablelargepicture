# Manual Startup Commands

This document contains all commands needed to start the Zoomable Image Processing System manually.

## Quick Start (Automated)

```bash
# Make scripts executable
chmod +x START_ALL.sh STOP_ALL.sh

# Start all services
./START_ALL.sh

# Stop all services
./STOP_ALL.sh
```

---

## Manual Step-by-Step Commands

### Phase 1: Start Docker Containers

```bash
# From project root directory
cd ~/projects/dad/proiectzoomable

# Make startup script executable
chmod +x start-up-networked.sh

# Start all 6 Docker containers
./start-up-networked.sh
```

**Expected Result:**
- 6 containers running: c01, c02, c03, c04, c05, c06
- Network `zoomable-net` created
- Ports mapped: 8080-8085, 1099-1100, 3000, 3306, 27017, 61616

**Verify:**
```bash
docker ps
```

---

### Phase 2: Setup Environment

```bash
# Make setup script executable
chmod +x setup-environment.sh

# Configure environment in all containers
./setup-environment.sh
```

**Expected Result:**
- Java 17, Maven, and TomEE configured in C01-C05
- Node.js 18 configured in C06
- Environment variables set in `/etc/profile.d/`

**Verify:**
```bash
docker exec c01 bash -c ". /etc/profile.d/java-env.sh && java -version"
docker exec c06 bash -c ". /etc/profile.d/node-env.sh && node --version"
```

---

### Phase 3: Start RMI Servers (C04, C05)

#### C04 - Top Half Image Processor

```bash
# Enter C04 container
docker exec -it c04 bash

# Inside C04 container
cd /app
chmod +x start-rmi-server.sh
./start-rmi-server.sh
```

**Expected Output:**
```
Building RMI Server...
Starting RMI Server on port 1099...
RMI Server bound and ready to accept requests
```

**Run in background (alternative):**
```bash
docker exec -d c04 bash -c "cd /app && ./start-rmi-server.sh > /app/logs/c04.log 2>&1"
```

#### C05 - Bottom Half Image Processor

```bash
# Enter C05 container
docker exec -it c05 bash

# Inside C05 container
cd /app
chmod +x start-rmi-server.sh
./start-rmi-server.sh
```

**Run in background (alternative):**
```bash
docker exec -d c05 bash -c "cd /app && ./start-rmi-server.sh > /app/logs/c05.log 2>&1"
```

**Verify RMI Servers:**
```bash
# Check if RMI registry is listening
docker exec c04 netstat -tuln | grep 1099
docker exec c05 netstat -tuln | grep 1099
```

---

### Phase 4: Start Data Layer (C06)

```bash
# Enter C06 container
docker exec -it c06 bash

# Inside C06 container
cd /app
chmod +x start-server.sh
./start-server.sh
```

**Expected Output:**
```
Installing MySQL, MongoDB...
Starting MySQL...
Starting MongoDB...
Installing Node.js dependencies...
Starting Node.js Server...
C06 Data Layer Server Started on port 3000
```

**Run in background (alternative):**
```bash
docker exec -d c06 bash -c "cd /app/c06 && ./start-server.sh > /app/logs/c06.log 2>&1"
```

**Verify C06 Services:**
```bash
# Check MySQL
docker exec c06 mysql -u zoomable -pzoomable123 -e "SHOW DATABASES;"

# Check MongoDB
docker exec c06 mongosh --eval "db.adminCommand('ping')"

# Check Node.js server
curl http://localhost:3000/health
```

---

### Phase 5: Start JMS Broker (C02)

```bash
# Enter C02 container
docker exec -it c02 /bin/bash

# Inside C02 container
cd /app
chmod +x start-broker.sh
./start-broker.sh
```

**Expected Output:**
```
Starting JMS Broker (C02)...
Starting TomEE with ActiveMQ broker...
[TomEE startup logs]
INFO: Server startup in [xxxx] milliseconds
```

**Run in background (alternative):**
```bash
docker exec -d c02 bash -c "cd /app && ./start-broker.sh > /app/logs/c02.log 2>&1"
```

**Verify JMS Broker:**
```bash
# Check ActiveMQ port
docker exec c02 netstat -tuln | grep 61616

# Check TomEE HTTP port
docker exec c02 netstat -tuln | grep 8080
```

---

### Phase 6: Start EJB Orchestrator (C03)

```bash
# Enter C03 container
docker exec -it c03 bash

# Inside C03 container
cd /app
chmod +x start-orchestrator.sh
./start-orchestrator.sh
```

**Expected Output:**
```
Building and Deploying C03 Orchestrator...
Building WAR file...
BUILD SUCCESS
Deploying to TomEE...
Starting TomEE...
INFO: Deployment of web application archive [orchestrator.war] has finished
```

**Run in background (alternative):**
```bash
docker exec -d c03 bash -c "cd /app && ./start-orchestrator.sh > /app/logs/c03.log 2>&1"
```

**Verify C03:**
```bash
# Check TomEE is running
docker exec c03 netstat -tuln | grep 8080

# Check if WAR is deployed
docker exec c03 ls -l /opt/tomee/webapps/ | grep orchestrator
```

---

### Phase 7: Start REST Gateway (C01)

```bash
# Enter C01 container
docker exec -it c01 bash

# Inside C01 container
cd /app
chmod +x start-gateway.sh
./start-gateway.sh
```

**Expected Output:**
```
Building and Starting C01 Gateway...
Building JAR file...
BUILD SUCCESS
Starting C01 Gateway Application...
REST API will be available on port 8080
WebSocket will be available on port 8081

[INFO] REST API started on port 8080
[INFO] WebSocket server started on port 8081
[INFO] Connected to JMS broker at tcp://c02:61616
```

**Run in background (alternative):**
```bash
docker exec -d c01 bash -c "cd /app && ./start-gateway.sh > /app/logs/c01.log 2>&1"
```

**Verify C01:**
```bash
# Check REST API
curl http://localhost:8080/api/health

# Check WebSocket
docker exec c01 netstat -tuln | grep 8081

# Test image upload
curl -X POST http://localhost:8080/api/upload \
  -F "image=@test.bmp" \
  -F "operation=ZOOM_IN" \
  -F "percent=150"
```

---

### Phase 8: Open Frontend

```bash
# From your browser, open:
# file:///path/to/proiectzoomable/frontend/index.html

# Or serve with a simple HTTP server:
cd frontend
python3 -m http.server 8000

# Then open:
# http://localhost:8000
```

---

## Service Startup Order (Important!)

**Correct Order:**
1. **C04, C05** (RMI Servers) - Must be running before C03
2. **C06** (Data Layer) - Must be running before C03
3. **C02** (JMS Broker) - Must be running before C01 and C03
4. **C03** (Orchestrator) - Depends on C02, C04, C05, C06
5. **C01** (Gateway) - Depends on C02
6. **Frontend** - Last (depends on C01)

---

## Viewing Logs

### Real-time Logs

```bash
# C01 Gateway
docker exec c01 tail -f /app/logs/c01.log

# C02 JMS Broker
docker exec c02 tail -f /opt/tomee/logs/catalina.out

# C03 Orchestrator
docker exec c03 tail -f /opt/tomee/logs/catalina.out

# C04 RMI Server
docker exec c04 tail -f /app/logs/c04.log

# C05 RMI Server
docker exec c05 tail -f /app/logs/c05.log

# C06 Data Layer
docker exec c06 tail -f /app/logs/c06.log
```

### Check All Services Status

```bash
# Check which ports are listening
docker exec c01 netstat -tuln | grep -E '8080|8081'
docker exec c02 netstat -tuln | grep -E '8080|61616'
docker exec c03 netstat -tuln | grep 8080
docker exec c04 netstat -tuln | grep 1099
docker exec c05 netstat -tuln | grep 1099
docker exec c06 netstat -tuln | grep -E '3000|3306|27017'
```

---

## Troubleshooting

### Container Not Starting

```bash
# Check container status
docker ps -a

# Restart specific container
docker restart c01

# View container logs
docker logs c01
```

### Service Not Responding

```bash
# Enter container
docker exec -it c01 bash

# Check Java processes
ps aux | grep java

# Check port usage
netstat -tuln

# Restart service
cd /app
./start-gateway.sh
```

### Build Failures

```bash
# Clean Maven cache
docker exec c01 bash -c "cd /app && rm -rf target ~/.m2/repository"

# Rebuild
docker exec c01 bash -c "cd /app && mvn clean package"
```

### Permission Issues

```bash
# If running from host causes permission errors, always run inside container
docker exec -it c01 bash
cd /app
./start-gateway.sh
```

---

## Complete Reset

```bash
# Stop and remove all containers
docker stop c01 c02 c03 c04 c05 c06
docker rm c01 c02 c03 c04 c05 c06

# Remove network
docker network rm zoomable-net

# Remove build artifacts (from host)
cd ~/projects/dad/proiectzoomable
rm -rf c01/target c03/target c04/target c05/target
rm -rf c06/node_modules

# Start fresh
./START_ALL.sh
```

---

## Testing the Complete Flow

```bash
# 1. Check all services are running
curl http://localhost:8080/api/health
curl http://localhost:3000/health

# 2. Upload a test image
curl -X POST http://localhost:8080/api/upload \
  -F "image=@test.bmp" \
  -F "operation=ZOOM_IN" \
  -F "percent=150"

# Response should contain jobId
# {"success":true,"message":"Image uploaded successfully","jobId":"xxxx-xxxx-xxxx"}

# 3. Check job status
curl http://localhost:8080/api/jobs

# 4. Download processed image (when ready)
# The WebSocket will notify with imageId
curl http://localhost:3000/images/{imageId} -o result.bmp

# 5. Check SNMP metrics
curl http://localhost:3000/snmp
curl http://localhost:3000/snmp/c01
```

---

## Service URLs Summary

| Service | URL | Description |
|---------|-----|-------------|
| C01 REST API | http://localhost:8080/api | Upload images, check status |
| C01 WebSocket | ws://localhost:8081/ws/notifications | Real-time notifications |
| C02 JMS Broker | tcp://localhost:61616 | ActiveMQ broker |
| C03 Orchestrator | http://localhost:8083 | TomEE admin console |
| C06 REST API | http://localhost:3000 | Image download, SNMP metrics |
| MySQL | localhost:3306 | Database (user: zoomable/zoomable123) |
| MongoDB | localhost:27017 | Metrics database |
| Frontend | file:///.../frontend/index.html | Web UI |

---

## Quick Reference

```bash
# Start all
./START_ALL.sh

# Stop all
./STOP_ALL.sh

# View specific log
docker exec c01 tail -f /app/logs/c01.log

# Restart specific service
docker restart c01
docker exec -it c01 bash -c "cd /app && ./start-gateway.sh"

# Check all services
docker ps
curl http://localhost:8080/api/health
```
