#!/bin/bash

# Source environment
. /etc/profile.d/java-env.sh

echo "=========================================="
echo "  Building and Starting JMS Broker (C02)"
echo "=========================================="

# Build the broker monitoring application
echo "Building broker monitoring WAR..."
cd /app
mvn clean package -DskipTests

if [ $? -ne 0 ]; then
    echo "✗ Build failed"
    exit 1
fi

echo "✓ Build successful"

# Check if TomEE is installed
if [ ! -d "/opt/tomee" ]; then
    echo "✗ TomEE not found. Please run setup-environment.sh first"
    exit 1
fi

# Clean old deployments
echo "Cleaning old deployments..."
rm -rf /opt/tomee/webapps/broker /opt/tomee/webapps/broker.war
rm -rf /opt/tomee/work/* /opt/tomee/temp/*

# Copy configuration files
echo "Copying configuration files..."
cp /app/conf/tomee.xml /opt/tomee/conf/ 2>/dev/null || echo "  Note: tomee.xml not copied"
cp /app/conf/activemq.xml /opt/tomee/conf/ 2>/dev/null || echo "  Note: activemq.xml not copied"

# Deploy broker monitoring WAR
echo "Deploying broker monitoring application..."
cp target/broker.war /opt/tomee/webapps/

# Start TomEE
echo "Starting TomEE with ActiveMQ broker..."
cd /opt/tomee/bin

# Make scripts executable
chmod +x *.sh

# Start TomEE
./catalina.sh run
