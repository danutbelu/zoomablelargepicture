#!/bin/bash

echo "=========================================="
echo "  Zoomable Image Processing System"
echo "  Starting 6 Docker Containers"
echo "=========================================="

# Stop and remove existing containers
echo "[1/3] Stopping existing containers..."
docker stop c01 c02 c03 c04 c05 c06 2>/dev/null
docker rm c01 c02 c03 c04 c05 c06 2>/dev/null

# Create Docker network
echo "[2/3] Creating Docker network 'zoomable-net'..."
docker network create zoomable-net 2>/dev/null || echo "Network already exists"

# Create volume directories for persistent data
echo "[3/3] Creating volume directories..."
mkdir -p c01 c02 c03 c04 c05 c06

# Start containers with network and port mappings
echo ""
echo "Starting containers..."

echo "  → C01 (REST API Gateway + JMS Publisher)"
docker run -dit \
  --name c01 \
  --network zoomable-net \
  --hostname c01 \
  -p 8080:8080 \
  -p 8081:8081 \
  -v $(pwd)/c01:/app \
  critoma/linux-u20-dev-security-ism

echo "  → C02 (JMS Broker - TomEE + ActiveMQ)"
docker run -dit \
  --name c02 \
  --network zoomable-net \
  --hostname c02 \
  -p 8082:8080 \
  -p 61616:61616 \
  -v $(pwd)/c02:/app \
  critoma/linux-u20-dev-security-ism

echo "  → C03 (EJB MDB + RMI Client Orchestrator)"
docker run -dit \
  --name c03 \
  --network zoomable-net \
  --hostname c03 \
  -p 8083:8080 \
  -v $(pwd)/c03:/app \
  critoma/linux-u20-dev-security-ism

echo "  → C04 (RMI Server - Top Half Image Processor)"
docker run -dit \
  --name c04 \
  --network zoomable-net \
  --hostname c04 \
  -p 8084:8080 \
  -p 1099:1099 \
  -v $(pwd)/c04:/app \
  critoma/linux-u20-dev-security-ism

echo "  → C05 (RMI Server - Bottom Half Image Processor)"
docker run -dit \
  --name c05 \
  --network zoomable-net \
  --hostname c05 \
  -p 8085:8080 \
  -p 1100:1099 \
  -v $(pwd)/c05:/app \
  critoma/linux-u20-dev-security-ism

echo "  → C06 (Node.js + MySQL + MongoDB + SNMP Collector)"
docker run -dit \
  --name c06 \
  --network zoomable-net \
  --hostname c06 \
  -p 3000:3000 \
  -p 3306:3306 \
  -p 27017:27017 \
  -v $(pwd)/c06:/app \
  critoma/linux-u20-dev-security-ism

echo ""
echo "=========================================="
echo "✓ All containers started successfully!"
echo "=========================================="
echo ""
echo "Container Status:"
docker ps --filter "name=c0" --format "table {{.Names}}\t{{.Status}}\t{{.Ports}}"
echo ""
echo "Port Mappings:"
echo "  C01: 8080 (REST API), 8081 (WebSocket)"
echo "  C02: 8082 (HTTP), 61616 (JMS Broker)"
echo "  C03: 8083 (HTTP)"
echo "  C04: 8084 (HTTP), 1099 (RMI)"
echo "  C05: 8085 (HTTP), 1100 (RMI)"
echo "  C06: 3000 (Node.js), 3306 (MySQL), 27017 (MongoDB)"
echo ""
echo "Next Steps:"
echo "  1. Run: ./setup-environment.sh (to install Java, Node.js, etc.)"
echo "  2. Build and deploy the applications"
echo "=========================================="
