#!/bin/bash
#
# Start All Services Script
# Simple and reliable startup for all 6 services
#

echo "=========================================="
echo "  Zoomable Image Processing System"
echo "  Starting All Services"
echo "=========================================="
echo ""

# Create logs directories
echo "Preparing containers..."
for container in c01 c02 c03 c04 c05 c06; do
    docker exec $container mkdir -p /app/logs 2>/dev/null || true
done

# Configure and start SNMP daemons (fixed for kernel 6.x compatibility)
echo "Configuring SNMP daemons..."
for container in c01 c02 c03 c04 c05 c06; do
    docker exec $container bash -c "
        cat > /etc/snmp/snmpd.conf << 'SNMPEOF'
# SNMP Configuration - Compatible with Linux kernel 6.x and WSL2
rocommunity public default
rwcommunity private localhost
syslocation \"Container $container\"
syscontact \"admin@zoomable.local\"
sysservices 72
agentAddress udp:161
dontLogTCPWrappersConnects yes
includeAllDisks 10%
load 12 10 5
extend uptime /bin/cat /proc/uptime
extend meminfo /bin/cat /proc/meminfo
proc mountd
proc ntalkd 4
proc sendmail 10 1
disk / 10000
master agentx
SNMPEOF
        killall snmpd 2>/dev/null || true
        sleep 1
        service snmpd start > /dev/null 2>&1
    " 2>/dev/null || true
done

# Clean up any existing processes
echo "Stopping existing services..."
docker exec c01 pkill -f java 2>/dev/null || true
docker exec c02 pkill -f catalina 2>/dev/null || true
docker exec c03 pkill -f catalina 2>/dev/null || true
docker exec c04 pkill -f java 2>/dev/null || true
docker exec c05 pkill -f java 2>/dev/null || true
docker exec c06 pkill -f node 2>/dev/null || true
docker exec c06 service mysql stop 2>/dev/null || true
docker exec c06 service mongod stop 2>/dev/null || true

sleep 2

echo ""
echo "=========================================="
echo "Starting Services (this takes ~3 minutes)"
echo "=========================================="

# Start C04 - RMI Server (Top Half)
echo ""
echo "[1/6] Starting C04 - RMI Server (Top Half)..."
docker exec -d c04 bash -c "cd /app && ./start-rmi-server.sh > /app/logs/c04.log 2>&1"
echo "      C04 started in background"

# Start C05 - RMI Server (Bottom Half)
echo ""
echo "[2/6] Starting C05 - RMI Server (Bottom Half)..."
docker exec -d c05 bash -c "cd /app && ./start-rmi-server.sh > /app/logs/c05.log 2>&1"
echo "      C05 started in background"

# Wait for RMI servers to build
echo "      Waiting 30 seconds for Maven builds..."
sleep 30

# Start C06 - Data Layer
echo ""
echo "[3/6] Starting C06 - Data Layer (MySQL + MongoDB + Node.js)..."
# Fix databases first
docker exec c06 bash -c "
    mkdir -p /data/db
    chown -R mongodb:mongodb /data/db 2>/dev/null || true
    mongod --dbpath /data/db --bind_ip 0.0.0.0 --logpath /var/log/mongodb-current.log --fork
    service mysql start
    # Configure MySQL for large images (512MB packets)
    if ! grep -q '^max_allowed_packet = 512M' /etc/mysql/mysql.conf.d/mysqld.cnf 2>/dev/null; then
        echo 'max_allowed_packet = 512M' >> /etc/mysql/mysql.conf.d/mysqld.cnf
        service mysql restart
        sleep 2
    fi
    mysql -u root -e \"ALTER USER 'root'@'localhost' IDENTIFIED WITH mysql_native_password BY ''; FLUSH PRIVILEGES;\" 2>/dev/null || true
    mysql -u root -e \"CREATE DATABASE IF NOT EXISTS zoomable_images;\" 2>/dev/null || true
" > /dev/null 2>&1
sleep 5
# Start Node.js API
docker exec -d c06 bash -c ". /etc/profile.d/node-env.sh && cd /app && node src/server.js > /app/logs/c06.log 2>&1"
echo "      C06 started in background"
echo "      Waiting 10 seconds for services..."
sleep 10

# Start C02 - JMS Broker
echo ""
echo "[4/6] Starting C02 - JMS Broker (TomEE + ActiveMQ)..."
docker exec c02 bash -c "cp /app/conf/tomee.xml /opt/tomee/conf/ 2>/dev/null || true"
docker exec -d c02 bash -c "cd /app && ./start-broker.sh > /app/logs/c02.log 2>&1"
echo "      C02 started in background"
echo "      Waiting 35 seconds for ActiveMQ to be ready..."
sleep 35
# Verify C02 is listening
if docker exec c02 netstat -tuln 2>/dev/null | grep -q ":61616 "; then
    echo "      ✓ ActiveMQ ready on port 61616"
else
    echo "      ⚠ ActiveMQ not ready yet, waiting 10 more seconds..."
    sleep 10
fi

# Start C03 - Orchestrator
echo ""
echo "[5/6] Starting C03 - Orchestrator (EJB MDB)..."
docker exec -d c03 bash -c "cd /app && ./start-orchestrator.sh > /app/logs/c03.log 2>&1"
echo "      C03 started in background"
echo "      Waiting 30 seconds for deployment..."
sleep 30

# Start C01 - Gateway
echo ""
echo "[6/6] Starting C01 - REST Gateway + WebSocket..."
docker exec -d c01 bash -c "cd /app && ./start-gateway.sh > /app/logs/c01.log 2>&1"
echo "      C01 started in background"
echo "      Waiting 20 seconds for gateway..."
sleep 20
# Verify C01 is listening
if docker exec c01 netstat -tuln 2>/dev/null | grep -q ":8080 "; then
    echo "      ✓ Gateway ready on ports 8080/8081"
else
    echo "      ⚠ Gateway failed to start, retrying..."
    docker exec c01 pkill -f java 2>/dev/null || true
    sleep 3
    docker exec -d c01 bash -c "cd /app && ./start-gateway.sh > /app/logs/c01.log 2>&1"
    sleep 15
fi

# Verify services
echo ""
echo "=========================================="
echo "Verifying Services..."
echo "=========================================="
echo ""

check_port() {
    docker exec $1 netstat -tuln 2>/dev/null | grep -q ":$2 " && echo "✓" || echo "✗"
}

echo "C04 RMI (1099):      $(check_port c04 1099)"
echo "C05 RMI (1099):      $(check_port c05 1099)"
echo "C06 MySQL (3306):    $(check_port c06 3306)"
echo "C06 MongoDB (27017): $(check_port c06 27017)"
echo "C06 Node.js (3000):  $(check_port c06 3000)"
echo "C02 ActiveMQ (61616):$(check_port c02 61616)"
echo "C03 TomEE (8080):    $(check_port c03 8080)"
echo "C01 REST (8080):     $(check_port c01 8080)"
echo "C01 WebSocket (8081):$(check_port c01 8081)"

echo ""
echo "=========================================="
echo "Startup Complete!"
echo "=========================================="
echo ""
echo "Access the system:"
echo "  Web UI:  Open frontend/index.html"
echo "  API:     http://localhost:8080/api/upload"
echo "  Test:    curl http://localhost:8080/api/health"
echo ""
echo "View logs:"
echo "  docker exec c01 tail -f /app/logs/c01.log"
echo "  docker exec c02 tail -f /app/logs/c02.log"
echo "  docker exec c06 tail -f /app/logs/c06.log"
echo ""
echo "Stop services:"
echo "  ./stop-all-services.sh"
echo ""
