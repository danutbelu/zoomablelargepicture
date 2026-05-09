# C02 - JMS Broker Configuration

This container runs Apache TomEE with embedded ActiveMQ as the JMS message broker.

## Components

- **Apache TomEE 10**: Jakarta EE application server
- **ActiveMQ**: Embedded JMS broker
- **Port 61616**: JMS broker TCP connector
- **Port 8080**: TomEE HTTP interface

## JMS Destinations

### Topic: `image.processing`
- Publisher: C01 (REST API Gateway)
- Subscriber: C03 (MDB Orchestrator)
- Purpose: Distribute image processing requests

### Queue: `job.completion`
- Publisher: C03 (MDB Orchestrator)
- Subscriber: C01 (REST API Gateway)
- Purpose: Notify when image processing is complete

## Configuration Files

1. **tomee.xml**: Defines JMS resources (Topic, Queue, ConnectionFactory)
2. **activemq.xml**: ActiveMQ broker configuration

## Setup Instructions

1. Install TomEE (run from host):
   ```bash
   docker exec c02 bash -c "cd /opt && \
     wget https://dlcdn.apache.org/tomee/tomee-10.0.0-M3/apache-tomee-10.0.0-M3-plume.tar.gz && \
     tar -xzf apache-tomee-10.0.0-M3-plume.tar.gz && \
     ln -s apache-tomee-plume-10.0.0-M3 tomee"
   ```

2. Copy configuration files:
   ```bash
   docker cp c02/conf/tomee.xml c02:/opt/tomee/conf/
   docker cp c02/conf/activemq.xml c02:/opt/tomee/conf/
   ```

3. Start TomEE:
   ```bash
   docker exec -d c02 bash -c "export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && \
     /opt/tomee/bin/catalina.sh run"
   ```

## Verification

Check if broker is running:
```bash
docker exec c02 bash -c "netstat -tuln | grep 61616"
docker logs c02 | grep -i "activemq"
```

## Monitoring

Access TomEE manager (if enabled):
- URL: http://localhost:8082/manager
- Default credentials: tomee/tomee (change in production)
