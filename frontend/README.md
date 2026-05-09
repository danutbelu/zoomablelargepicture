# Frontend - Web Interface

Simple HTML/CSS/JavaScript web interface for the Zoomable Image Processing System.

## Quick Start

### Option 1: HTTP Server (Recommended)

```bash
./start-frontend.sh
```

Then open http://localhost:8000 in your browser.

### Option 2: Direct File Access

Simply open `index.html` in your browser (double-click the file).

**Note**: Some browsers may have CORS restrictions with file:// protocol. Use Option 1 if you encounter issues.

## Prerequisites

Make sure the backend services are running:

```bash
cd ..
./start-all-services.sh
```

## Usage

1. Click "Choose File" or drag-and-drop a BMP image
2. Select operation (Zoom In or Zoom Out)
3. Choose zoom percentage (10-500%)
4. Click "Upload and Process"
5. Wait for processing (progress bar shows status)
6. Download the processed image when ready

## Files

- `index.html` - Main HTML page
- `css/style.css` - Styles
- `js/config.js` - API configuration
- `js/websocket.js` - WebSocket client
- `js/app.js` - Application logic

## API Endpoints

- REST API: http://localhost:8080/api/upload
- WebSocket: ws://localhost:8081/ws/notifications
