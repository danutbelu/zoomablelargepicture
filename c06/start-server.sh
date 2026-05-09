#!/bin/bash

echo "=========================================="
echo "  C06 - Data Layer Server"
echo "  Node.js + MySQL + MongoDB + SNMP"
echo "=========================================="

# ===================================
# Environment Setup
# ===================================

echo ""
echo "[1/8] Loading environment..."

# Source environment variables
if [ -f env.sh ]; then
    source env.sh
    echo "  ✓ Environment loaded from /app/env.sh"
else
    echo "  ⚠ Warning: /app/env.sh not found, using system defaults"
fi

# Set Node.js environment
export NODE_ENV=${NODE_ENV:-production}

# ===================================
# Install Dependencies
# ===================================

echo ""
echo "[2/8] Installing system dependencies..."

# Update package list
apt-get update -qq

# Install MySQL if not present
if ! command -v mysql &> /dev/null; then
    echo "  Installing MySQL Server..."
    DEBIAN_FRONTEND=noninteractive apt-get install -y -qq mysql-server > /dev/null
    echo "  ✓ MySQL installed"
else
    echo "  ✓ MySQL already installed"
fi

# Install MongoDB if not present
if ! command -v mongod &> /dev/null; then
    echo "  Installing MongoDB..."

    # Import MongoDB GPG key
    wget -qO - https://www.mongodb.org/static/pgp/server-6.0.asc | apt-key add - > /dev/null 2>&1

    # Add MongoDB repository
    echo "deb [ arch=amd64,arm64 ] https://repo.mongodb.org/apt/ubuntu focal/mongodb-org/6.0 multiverse" | \
        tee /etc/apt/sources.list.d/mongodb-org-6.0.list > /dev/null

    # Install MongoDB
    apt-get update -qq
    apt-get install -y -qq mongodb-org > /dev/null
    echo "  ✓ MongoDB installed"
else
    echo "  ✓ MongoDB already installed"
fi

# Install SNMP daemon if not present
if ! command -v snmpd &> /dev/null; then
    echo "  Installing SNMP daemon..."
    apt-get install -y -qq snmpd snmp > /dev/null
    echo "  ✓ SNMP daemon installed"
else
    echo "  ✓ SNMP daemon already installed"
fi

# ===================================
# Configure SNMP
# ===================================

echo ""
echo "[3/8] Configuring SNMP daemon..."

# Backup original config
if [ -f /etc/snmp/snmpd.conf ] && [ ! -f /etc/snmp/snmpd.conf.bak ]; then
    cp /etc/snmp/snmpd.conf /etc/snmp/snmpd.conf.bak
fi

# Create minimal SNMP configuration
cat > /etc/snmp/snmpd.conf << 'EOF'
# SNMP Daemon Configuration for C06

# Community string (read-only)
rocommunity public default

# System information
syslocation "Container C06"
syscontact "admin@zoomable.local"
sysservices 72

# Listen on all interfaces
agentAddress udp:161

# Basic system monitoring
includeAllDisks 10%
load 12 10 5

# Disable auth traps
dontLogTCPWrappersConnects yes
EOF

echo "  ✓ SNMP daemon configured"

# ===================================
# Start MySQL
# ===================================

echo ""
echo "[4/8] Starting MySQL..."

# Start MySQL service
service mysql start > /dev/null 2>&1

# Wait for MySQL to be ready
for i in {1..30}; do
    if mysqladmin ping > /dev/null 2>&1; then
        echo "  ✓ MySQL is running"
        break
    fi

    if [ $i -eq 30 ]; then
        echo "  ✗ MySQL failed to start"
        exit 1
    fi

    sleep 1
done

# Configure MySQL max_allowed_packet for large images
echo "  Configuring MySQL for large images..."
if ! grep -q "^max_allowed_packet = 512M" /etc/mysql/mysql.conf.d/mysqld.cnf 2>/dev/null; then
    echo "max_allowed_packet = 512M" >> /etc/mysql/mysql.conf.d/mysqld.cnf
    service mysql restart > /dev/null 2>&1
    sleep 3
    echo "  ✓ MySQL configured with 512MB max packet size"
else
    echo "  ✓ MySQL already configured for large packets"
fi

# Configure MySQL root password if needed
mysql -u root -e "SELECT 1" > /dev/null 2>&1
if [ $? -ne 0 ]; then
    echo "  Setting MySQL root password..."
    mysqladmin -u root password 'root123'
fi

# Create database and user
echo "  Creating database and user..."
mysql -u root -proot123 << 'EOSQL'
CREATE DATABASE IF NOT EXISTS zoomable_images;
CREATE USER IF NOT EXISTS 'zoomable'@'%' IDENTIFIED BY 'zoomable123';
GRANT ALL PRIVILEGES ON zoomable_images.* TO 'zoomable'@'%';
FLUSH PRIVILEGES;
EOSQL

echo "  ✓ Database and user created"

# ===================================
# Initialize MySQL Schema
# ===================================

echo ""
echo "[5/8] Initializing MySQL schema..."

cd /app

if [ -f sql/schema.sql ]; then
    mysql -u root -proot123 zoomable_images < sql/schema.sql
    echo "  ✓ Schema initialized"
else
    echo "  ⚠ Warning: sql/schema.sql not found"
fi

# ===================================
# Start MongoDB
# ===================================

echo ""
echo "[6/8] Starting MongoDB..."

# Create MongoDB data directory
mkdir -p /data/db
chown -R mongodb:mongodb /data/db

# Start MongoDB service
service mongod start > /dev/null 2>&1

# Wait for MongoDB to be ready
for i in {1..30}; do
    if mongosh --eval "db.adminCommand('ping')" > /dev/null 2>&1; then
        echo "  ✓ MongoDB is running"
        break
    fi

    if [ $i -eq 30 ]; then
        echo "  ✗ MongoDB failed to start"
        exit 1
    fi

    sleep 1
done

# ===================================
# Start SNMP Daemon
# ===================================

echo ""
echo "[7/8] Starting SNMP daemon..."

service snmpd start > /dev/null 2>&1
echo "  ✓ SNMP daemon started"

# ===================================
# Install Node.js Dependencies
# ===================================

echo ""
echo "[8/8] Installing Node.js dependencies..."

cd /app

if [ -f package.json ]; then
    npm install --silent
    echo "  ✓ Dependencies installed"
else
    echo "  ✗ Error: package.json not found"
    exit 1
fi

# ===================================
# Start Node.js Server
# ===================================

echo ""
echo "=========================================="
echo "  Starting Node.js Server"
echo "=========================================="

# Start the server
node src/server.js
