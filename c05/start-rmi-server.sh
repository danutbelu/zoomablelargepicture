#!/bin/bash

# Source environment
. /etc/profile.d/java-env.sh

echo "Building C05 RMI Server..."
cd /app
mvn clean package -DskipTests

if [ $? -eq 0 ]; then
    echo "✓ Build successful"
    echo "Starting RMI Server (Bottom Half Processor) on port 1099..."
    java -Djava.rmi.server.hostname=c05 \
         -jar target/processor-rmi-server-1.0.0.jar \
         "BottomHalfProcessor" 1099
else
    echo "✗ Build failed"
    exit 1
fi
