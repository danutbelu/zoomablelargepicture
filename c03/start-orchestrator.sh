#!/bin/bash

# Source environment
. /etc/profile.d/java-env.sh

echo "=========================================="
echo "  Building and Deploying C03 Orchestrator"
echo "=========================================="

# Build the project
echo "Building WAR file..."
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

# Clean old deployments and temp files
echo "Cleaning old deployments..."
rm -rf /opt/tomee/webapps/orchestrator /opt/tomee/webapps/orchestrator.war
rm -rf /opt/tomee/work/* /opt/tomee/temp/*

# Copy TomEE configuration (JMS connection to C02)
echo "Configuring TomEE..."
cp /app/conf/tomee.xml /opt/tomee/conf/

# Deploy to TomEE
echo "Deploying to TomEE..."
cp target/orchestrator.war /opt/tomee/webapps/

# Start TomEE
echo "Starting TomEE..."
cd /opt/tomee/bin
chmod +x *.sh
./catalina.sh run
