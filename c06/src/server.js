/**
 * C06 - Data Layer Server
 * Node.js Express server with MySQL and MongoDB
 */

const express = require('express');
const cors = require('cors');
const morgan = require('morgan');
require('dotenv').config();

const mysql = require('./db/mysql');
const mongodb = require('./db/mongodb');
const imagesRouter = require('./routes/images');
const snmpRouter = require('./routes/snmp');
const snmpCollector = require('./services/snmpCollector');

const app = express();
const PORT = process.env.PORT || 3000;

// ===================================
// Middleware
// ===================================

// CORS
app.use(cors({
    origin: process.env.CORS_ORIGIN || '*',
    credentials: true
}));

// Logging
if (process.env.NODE_ENV !== 'production') {
    app.use(morgan('dev'));
}

// Body parsing
app.use(express.json());
app.use(express.urlencoded({ extended: true }));

// ===================================
// Routes
// ===================================

// Health check
app.get('/health', (req, res) => {
    res.json({
        status: 'OK',
        timestamp: new Date().toISOString(),
        uptime: process.uptime()
    });
});

// API routes
app.use('/api/images', imagesRouter);
app.use('/api/snmp', snmpRouter);

// Direct image download (for frontend)
app.use('/images', imagesRouter);

// SNMP data (for frontend)
app.use('/snmp', snmpRouter);

// Root endpoint
app.get('/', (req, res) => {
    res.json({
        name: 'C06 - Data Layer API',
        version: '1.0.0',
        endpoints: {
            health: '/health',
            images: {
                store: 'POST /api/images',
                download: 'GET /images/:imageId',
                list: 'GET /api/images'
            },
            snmp: {
                all: 'GET /snmp',
                container: 'GET /snmp/:container',
                history: 'GET /snmp/:container/history'
            }
        }
    });
});

// 404 handler
app.use((req, res) => {
    res.status(404).json({
        error: 'Not found',
        path: req.path
    });
});

// Error handler
app.use((err, req, res, next) => {
    console.error('Error:', err);
    res.status(500).json({
        error: 'Internal server error',
        message: err.message
    });
});

// ===================================
// Database Initialization
// ===================================

async function initializeDatabases() {
    console.log('========================================');
    console.log('  Initializing Databases');
    console.log('========================================');

    // Connect to MongoDB
    const mongoConnected = await mongodb.connect();
    if (!mongoConnected) {
        console.error('Failed to connect to MongoDB');
        process.exit(1);
    }

    // Initialize MySQL schema
    const mysqlInitialized = await mysql.initializeSchema();
    if (!mysqlInitialized) {
        console.error('Failed to initialize MySQL schema');
        process.exit(1);
    }

    // Test MySQL connection
    const mysqlConnected = await mysql.testConnection();
    if (!mysqlConnected) {
        console.error('Failed to connect to MySQL');
        process.exit(1);
    }

    console.log('✓ All databases initialized successfully');
}

// ===================================
// Server Startup
// ===================================

async function startServer() {
    try {
        // Initialize databases
        await initializeDatabases();

        // Start Express server
        app.listen(PORT, () => {
            console.log('========================================');
            console.log('  C06 Data Layer Server Started');
            console.log('========================================');
            console.log(`  HTTP Server:  http://localhost:${PORT}`);
            console.log(`  Environment:  ${process.env.NODE_ENV || 'development'}`);
            console.log('');
            console.log('  Endpoints:');
            console.log(`    POST /api/images      - Store image`);
            console.log(`    GET  /images/:id      - Download image`);
            console.log(`    GET  /snmp            - View metrics`);
            console.log('========================================');
        });

        // Start SNMP collector
        if (process.env.NODE_ENV !== 'test') {
            snmpCollector.start();
        }

    } catch (error) {
        console.error('Failed to start server:', error);
        process.exit(1);
    }
}

// ===================================
// Graceful Shutdown
// ===================================

process.on('SIGTERM', gracefulShutdown);
process.on('SIGINT', gracefulShutdown);

async function gracefulShutdown() {
    console.log('\nShutting down gracefully...');

    // Stop SNMP collector
    snmpCollector.stop();

    // Close database connections
    await mysql.close();
    await mongodb.close();

    console.log('Shutdown complete');
    process.exit(0);
}

// ===================================
// Start
// ===================================

startServer();

module.exports = app;
