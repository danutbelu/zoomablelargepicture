# Zoomable Image Processing System

Distributed BMP image processing system with zoom in/out capabilities across 6 Docker containers.

## 🎯 Quick Start

**To start the entire system, run these 4 commands:**

```bash
chmod +x *.sh
./start-up-networked.sh       # Start Docker containers
./setup-environment.sh         # Configure environment (first time only)
./start-all-services.sh        # Start all services
```

**📖 For detailed instructions, see [QUICKSTART.md](QUICKSTART.md)**

---

## 📁 Essential Files

### Scripts (Only These 4!)
- **`start-up-networked.sh`** - Start Docker containers
- **`setup-environment.sh`** - Configure environment
- **`start-all-services.sh`** - Start all services
- **`stop-all-services.sh`** - Stop all services

### Documentation
- **`QUICKSTART.md`** ⭐ **START HERE!**
- **`MANUAL_COMMANDS.md`** - Detailed manual
- **`IMPLEMENTATION_PLAN.md`** - Implementation
- **`SYSTEM_DOCUMENTATION.md`** - Architecture

---

## 🏗️ Architecture

```
Frontend ←─────────────────────────────────────┐
   ↕ (HTTP + WebSocket)                        │
C01 (Gateway) ─→ C02 (JMS Topic) ─→ C03 (Orchestrator)
   ↑                                   ├─→ C04 (RMI Top)
   │                                   ├─→ C05 (RMI Bottom)
   │                                   └─→ C06 (Data Layer)
   └────────── HTTP Callback ──────────┘

Flow: Upload → JMS Topic → Process → HTTP Callback → WebSocket → Frontend
```

---

## 🌐 Access

**Frontend:**
```bash
cd frontend && chmod +x frontend.sh && ./start-frontend.sh
# Then open http://localhost:8000
```

**API:**
- http://localhost:8080/api/upload

---

## 🛑 Stop

```bash
./stop-all-services.sh
```

---

**🚀 See [QUICKSTART.md](QUICKSTART.md) for complete guide**
