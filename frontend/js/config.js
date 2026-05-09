/**
 * Configuration for Zoomable Image Processor Frontend
 * Adjust these URLs based on your deployment environment
 */

const CONFIG = {
    // C01 REST API Gateway
    API_BASE_URL: 'http://localhost:8080',
    API_ENDPOINTS: {
        UPLOAD: '/api/upload',          // POST - Upload image with zoom parameters
        STATUS: '/api/status',          // GET - Check job status by jobId
        JOBS: '/api/jobs'               // GET - Get list of recent jobs
    },

    // C01 WebSocket for real-time notifications
    WEBSOCKET_URL: 'ws://localhost:8081/ws/notifications',

    // C06 Node.js Server for image download
    DOWNLOAD_BASE_URL: 'http://localhost:3000',
    DOWNLOAD_ENDPOINTS: {
        IMAGE: '/images',               // GET - Download processed image by imageId
        SNMP: '/snmp'                   // GET - View SNMP metrics
    },

    // Application Settings
    MAX_FILE_SIZE: 1024 * 1024 * 1024,   // 10 MB in bytes
    ALLOWED_MIME_TYPES: ['image/bmp', 'image/x-bmp'],
    ALLOWED_EXTENSIONS: ['.bmp'],

    // UI Settings
    TOAST_DURATION: 5000,              // Toast notification duration (ms)
    RECONNECT_INTERVAL: 3000,          // WebSocket reconnect interval (ms)
    MAX_RECONNECT_ATTEMPTS: 10,

    // Processing Steps for UI
    PROCESSING_STEPS: [
        { id: 1, label: 'Upload to C01 Gateway' },
        { id: 2, label: 'Publish to JMS Topic (C02)' },
        { id: 3, label: 'MDB Orchestrator (C03) processing' },
        { id: 4, label: 'Parallel RMI calls (C04 + C05)' },
        { id: 5, label: 'Store in database (C06)' },
        { id: 6, label: 'Ready for download' }
    ]
};

// Make CONFIG available globally
window.CONFIG = CONFIG;
