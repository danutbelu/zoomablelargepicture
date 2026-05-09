# Zoomable Image Processing System - Quick Start Guide

## 📁 Project Structure

```
proiectzoomable/
├── start-up-networked.sh      # Step 1: Start Docker containers
├── setup-environment.sh        # Step 2: Configure environment
├── start-all-services.sh       # Step 3: Start all services
├── stop-all-services.sh        # Stop everything
├── c01/ ... c06/              # Service directories
└── frontend/                   # Web interface
```

## 🚀 Quick Start (3 Steps)

### First Time Setup

```bash
# 1. Start Docker containers
./start-up-networked.sh

# 2. Configure environment (only needed once)
./setup-environment.sh

# 3. Start all services
./start-all-services.sh
```

**That's it!** The system will start all 6 services automatically.

---

## 🔄 Daily Usage

After the first setup, you only need:

```bash
# Start everything
./start-all-services.sh

# Stop everything
./stop-all-services.sh
```

---

## 📊 Access the System

Once services are started:

### Start the Frontend

```bash
# In a new terminal
cd frontend
./start-frontend.sh
```

Then open http://localhost:8000 in your browser.

**Alternative**: Just double-click `frontend/index.html` to open it directly.

### API Access

- **REST API**: http://localhost:8080/api/upload
- **Health Check**: `curl http://localhost:8080/api/health`

---

## 🔍 Check Service Status

```bash
# Check if all services are running
docker ps

# Check specific service logs
docker exec c01 tail -f /app/logs/c01.log
docker exec c02 tail -f /opt/tomee/logs/catalina.out
docker exec c03 tail -f /opt/tomee/logs/catalina.out
docker exec c04 tail -f /app/logs/c04.log
docker exec c05 tail -f /app/logs/c05.log
docker exec c06 tail -f /app/logs/c06.log
```

---

## 🧪 Test the System

```bash
# Upload and process an image
curl -X POST http://localhost:8080/api/upload \
  -F "image=@your-image.bmp" \
  -F "operation=ZOOM_IN" \
  -F "percent=150"
```

---

## 🛠️ Manual Service Start (If Automated Fails)

If `start-all-services.sh` fails, start each service manually in separate terminals:

```bash
# Terminal 1 - C04 (RMI Server Top)
docker exec -it c04 bash
cd /app && ./start-rmi-server.sh

# Terminal 2 - C05 (RMI Server Bottom)
docker exec -it c05 bash
cd /app && ./start-rmi-server.sh

# Terminal 3 - C06 (Data Layer)
docker exec -it c06 bash
cd /app/c06 && ./start-server.sh

# Terminal 4 - C02 (JMS Broker)
docker exec -it c02 bash
cd /app && ./start-broker.sh

# Terminal 5 - C03 (Orchestrator)
docker exec -it c03 bash
cd /app && ./start-orchestrator.sh

# Terminal 6 - C01 (Gateway)
docker exec -it c01 bash
cd /app && ./start-gateway.sh
```

**Important**: Wait ~30 seconds between starting each service.

---

## 🏗️ System Architecture

| Container | Role | Port(s) |
|-----------|------|---------|
| C01 | REST Gateway + WebSocket | 8080, 8081 |
| C02 | JMS Broker (TomEE + ActiveMQ) | 61616, 8082 |
| C03 | EJB MDB Orchestrator | 8083 |
| C04 | RMI Server (Top Half) | 1099 |
| C05 | RMI Server (Bottom Half) | 1099 (mapped to 1100) |
| C06 | Data Layer (MySQL + MongoDB + Node.js) | 3000, 3306, 27017 |

---

## 📝 Important Notes

1. **Startup Order Matters**: Services must start in this order:
   - C04, C05 (RMI Servers)
   - C06 (Data Layer)
   - C02 (JMS Broker)
   - C03 (Orchestrator)
   - C01 (Gateway)

2. **Startup Time**: Full startup takes ~2-3 minutes (includes Maven builds)

3. **First Build**: First time will be slower due to Maven dependency downloads

4. **SNMP Warnings**: Harmless warnings about `/proc/net/snmp` can be ignored

---

## 🐛 Troubleshooting

### Services Won't Start

```bash
# Check if containers are running
docker ps

# Restart containers if needed
docker restart c01 c02 c03 c04 c05 c06

# Try manual start (see section above)
```

### Port Already in Use

```bash
# Find and kill process using port 8080
sudo lsof -ti:8080 | xargs kill -9

# Or stop all services first
./stop-all-services.sh
```

### Environment Variables Not Set

```bash
# Re-run environment setup
./setup-environment.sh

# Or manually in container
docker exec -it c01 bash
source /etc/bash.bashrc
echo $JAVA_HOME
```

---

## 📚 Full Documentation

- **Complete Manual**: See `MANUAL_COMMANDS.md` for detailed commands
- **Architecture**: See `IMPLEMENTATION_PLAN.md` for system design
- **Component Docs**: Check README.md files in each c01-c06 directory

---

## 🆘 Need Help?

1. Check logs (commands shown above)
2. Review `MANUAL_COMMANDS.md` for detailed troubleshooting
3. Try manual startup to isolate which service is failing
