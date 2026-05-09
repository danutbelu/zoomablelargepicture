/**
 * SNMP monitoring API routes
 */

const express = require('express');
const mongodb = require('../db/mongodb');

const router = express.Router();

/**
 * GET latest metrics for all containers
 */
router.get('/', async(_request, response) => {
    try {
        console.info("Fetching latest SNMP metrics for all containers...");

        const metrics = await mongodb.getAllLatestMetrics();

        response.json({
            metrics: metrics,
            count: metrics.length,
            timestamp: new Date().toISOString()
        });
    }
    catch(error) {
        const errorMessage = `Failed to get metrics for all containers`;
        console.error(errorMessage);

        response.status(500).json({
            error: errorMessage
        });
    }
});

/**
 * GET /snmp/:container
 * Get latest metrics for specific container
 */
router.get('/:container', async(request, response) => {
    try {
        const container = request.params.container;
        console.log(`Fetching SNMP metrics for container: ${container}`);

        const metrics = await mongodb.getLatestMetrics(container);
        if(!metrics) {
            return response.status(404).json({
                error: `No metrics found for {container}`,
                container: container
            });
        }
        else {
            response.json(metrics);
        }
    }
    catch(error) {
        const errorMessage = `Failed to get metrics`;
        console.error(errorMessage);

        response.status(500).json({
            error: errorMessage
        });
    }
});

/**
 * GET /snmp/:container/history 
 */
router.get('/:container/history', async (request, response) => {
   const container = request.params.container;
   const limit = parseInt(request.query.limit) || 100;

   console.info(`Fetching metrics history for conatier ${container} limit = ${limit}`);
   const metrics = await mongodb.getMetricsHistory(container, limit);
   
   response.json({
    container: container,
    metrics: metrics,
    count: metrics.count
   })
});

router.get('/stats', async (_request, response) => {
    try {
        const stats = await mongodb.getStats();
        
        response.json({
            ...await mongodb.getStats(),
            timestamp: new Date().toISOString()
        });
    }
    catch(error) {
        const errorMessage = `✗ Failed to get stats: ${error.message}`;
        console.error(errorMessage);

        response.status(500).json({
            error: 'Failed to retrieve statitics',
            message: error.message
        })
    }
});

module.exports = router;