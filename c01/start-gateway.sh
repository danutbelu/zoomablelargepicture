#!/bin/bash

# Source environment
if [ -f /etc/profile.d/java-env.sh ]; then
    . /etc/profile.d/java-env.sh
fi

echo "=========================================="
echo "  Building and Starting C01 Gateway"
echo "=========================================="

# Determine working directory
if [ -d "/app" ]; then
    WORK_DIR="/app"
else
    WORK_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
fi

# Create logs directory
mkdir -p "$WORK_DIR/logs"

# Build the project
echo "Building JAR file..."
cd "$WORK_DIR"
mvn clean package -DskipTests

if [ $? -ne 0 ]; then
    echo "✗ Build failed"
    exit 1
fi

echo "✓ Build successful"

# Check if JAR exists
JAR_FILE="target/gateway-api-1.0.0.jar"
if [ ! -f "$JAR_FILE" ]; then
    echo "✗ JAR file not found: $JAR_FILE"
    exit 1
fi

# Start the application
echo ""
echo "Starting C01 Gateway Application..."
echo "REST API will be available on port 8080"
echo "WebSocket will be available on port 8081"
echo ""

java -Xmx512m \
     -Djava.net.preferIPv4Stack=true \
     -jar "$JAR_FILE"
