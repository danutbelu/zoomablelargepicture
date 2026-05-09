/**
 * WebSocket Client for Real-Time Job Notifications
 * Connects to C01 Gateway WebSocket endpoint
 */

class WebSocketClient {
    constructor(url) {
        this.url = url;
        this.ws = null;
        this.reconnectAttempts = 0;
        this.maxReconnectAttempts = CONFIG.MAX_RECONNECT_ATTEMPTS;
        this.reconnectInterval = CONFIG.RECONNECT_INTERVAL;
        this.isIntentionallyClosed = false;
        this.eventHandlers = {
            open: [],
            message: [],
            close: [],
            error: []
        };
    }

    /**
     * Connect to WebSocket server
     */
    connect() {
        try {
            console.log('[WebSocket] Connecting to:', this.url);
            this.ws = new WebSocket(this.url);

            // Connection opened
            this.ws.addEventListener('open', (event) => {
                console.log('[WebSocket] Connected successfully');
                this.reconnectAttempts = 0;
                this.updateConnectionStatus(true);
                this.trigger('open', event);
            });

            // Listen for messages
            this.ws.addEventListener('message', (event) => {
                console.log('[WebSocket] Message received:', event.data);
                try {
                    const data = JSON.parse(event.data);
                    this.trigger('message', data);
                } catch (error) {
                    console.error('[WebSocket] Failed to parse message:', error);
                }
            });

            // Connection closed
            this.ws.addEventListener('close', (event) => {
                console.log('[WebSocket] Connection closed', event.code, event.reason);
                this.updateConnectionStatus(false);
                this.trigger('close', event);

                // Attempt to reconnect unless intentionally closed
                if (!this.isIntentionallyClosed) {
                    this.attemptReconnect();
                }
            });

            // Connection error
            this.ws.addEventListener('error', (event) => {
                console.error('[WebSocket] Error:', event);
                this.trigger('error', event);
            });

        } catch (error) {
            console.error('[WebSocket] Connection failed:', error);
            this.attemptReconnect();
        }
    }

    /**
     * Attempt to reconnect after connection loss
     */
    attemptReconnect() {
        if (this.reconnectAttempts >= this.maxReconnectAttempts) {
            console.error('[WebSocket] Max reconnection attempts reached');
            showToast('Failed to connect to server. Please refresh the page.', 'error');
			
            return;
        }

        this.reconnectAttempts++;
        console.log(`[WebSocket] Reconnecting... (Attempt ${this.reconnectAttempts}/${this.maxReconnectAttempts})`);

        setTimeout(() => {
            this.connect();
        }, this.reconnectInterval);
    }

    /**
     * Send message to server
     */
    send(data) {
        if (this.ws && this.ws.readyState === WebSocket.OPEN) {
            const message = typeof data === 'string' ? data : JSON.stringify(data);
            this.ws.send(message);
            console.log('[WebSocket] Message sent:', message);
        } else {
            console.warn('[WebSocket] Cannot send message, connection not open');
        }
    }

    /**
     * Close WebSocket connection
     */
    close() {
        this.isIntentionallyClosed = true;
        if (this.ws) {
            this.ws.close();
            console.log('[WebSocket] Connection closed intentionally');
        }
    }

    /**
     * Register event handler
     */
    on(event, callback) {
        if (this.eventHandlers[event]) {
            this.eventHandlers[event].push(callback);
        }
    }

    /**
     * Trigger event handlers
     */
    trigger(event, data) {
        if (this.eventHandlers[event]) {
            this.eventHandlers[event].forEach(callback => {
                try {
                    callback(data);
                } catch (error) {
                    console.error(`[WebSocket] Error in ${event} handler:`, error);
                }
            });
        }
    }

    /**
     * Update UI connection status indicator
     */
    updateConnectionStatus(isConnected) {
        const statusIndicator = document.getElementById('statusIndicator');
        const statusText = document.getElementById('statusText');

        if (statusIndicator && statusText) {
            if (isConnected) {
                statusIndicator.classList.remove('disconnected');
                statusIndicator.classList.add('connected');
                statusText.textContent = 'Connected';
            } else {
                statusIndicator.classList.remove('connected');
                statusIndicator.classList.add('disconnected');
                statusText.textContent = this.reconnectAttempts > 0
                    ? `Reconnecting... (${this.reconnectAttempts}/${this.maxReconnectAttempts})`
                    : 'Disconnected';
            }
        }
    }

    /**
     * Get connection state
     */
    isConnected() {
        return this.ws && this.ws.readyState === WebSocket.OPEN;
    }

    /**
     * Get ready state as string
     */
    getReadyState() {
        if (!this.ws) return 'CLOSED';

        const states = {
            [WebSocket.CONNECTING]: 'CONNECTING',
            [WebSocket.OPEN]: 'OPEN',
            [WebSocket.CLOSING]: 'CLOSING',
            [WebSocket.CLOSED]: 'CLOSED'
        };

        return states[this.ws.readyState] || 'UNKNOWN';
    }
}

// Initialize WebSocket client globally
let wsClient = null;

/**
 * Initialize WebSocket connection
 */
function initWebSocket() {
    wsClient = new WebSocketClient(CONFIG.WEBSOCKET_URL);

    // Register event handlers
    wsClient.on('open', () => {
        showToast('Connected to server', 'success');
    });

    wsClient.on('message', (data) => {
        handleWebSocketMessage(data);
    });

    wsClient.on('error', () => {
        showToast('WebSocket connection error', 'error');
    });

    // Connect
    wsClient.connect();
}

/**
 * Handle incoming WebSocket messages
 */
function handleWebSocketMessage(data) {
    console.log('[App] Processing WebSocket message:', data);

    // Check if this is a job completion notification
    if (data.jobId && data.status) {
        handleJobUpdate(data);
    }
}

/**
 * Handle job status updates from WebSocket
 */
function handleJobUpdate(update) {
    const currentJobId = document.getElementById('currentJobId')?.textContent;

    // Only process if this is the current job
    if (currentJobId && update.jobId === currentJobId) {
        console.log('[App] Job update for current job:', update);

        if (update.status === 'COMPLETED' || update.status === 'SUCCESS') {
            handleJobSuccess(update);
        } else if (update.status === 'FAILED' || update.status === 'ERROR') {
            handleJobFailure(update);
        } else {
            // Update progress
            updateProcessingProgress(update);
        }
    }
}

// Make WebSocket client available globally
window.wsClient = wsClient;
window.initWebSocket = initWebSocket;
