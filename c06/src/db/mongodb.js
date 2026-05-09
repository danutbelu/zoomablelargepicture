/**
 * MongoDB Connection and Models
 */

const mongoose = require('mongoose');
require('dotenv').config();

const MONGODB_URI = process.env.MONGODB_URI || 'mongodb://localhost:27017/zoomable_metrics';

/**
 * SNMP Metrics Schema
 */
const snmpMetricsSchema = new mongoose.Schema({
    container: {
        type: String,
        required: true,
        index: true
    },
    hostname: {
        type: String,
        required: true
    },
    osName: {
        type: String,
        default: 'Unknown'
    },
    cpuUsage: {
        type: Number,
        default: 0
    },
    ramUsed: {
        type: Number,
        default: 0
    },
    ramTotal: {
        type: Number,
        default: 0
    },
    ramUsagePercent: {
        type: Number,
        default: 0
    },
    uptime: {
        type: Number,
        default: 0
    },
    timestamp: {
        type: Date,
        default: Date.now,
        index: true
    }
}, {
    collection: 'snmp_metrics',
    timestamps: true
});

// Create indexes
snmpMetricsSchema.index({ container: 1, timestamp: -1 });
snmpMetricsSchema.index({ timestamp: -1 });

const SNMPMetrics = mongoose.model('SNMPMetrics', snmpMetricsSchema);

/**
 * Connect to MongoDB
 */
async function connect() {
    try {
        await mongoose.connect(MONGODB_URI, {
            useNewUrlParser: true,
            useUnifiedTopology: true
        });

        console.log('✓ MongoDB connected successfully');
        console.log(`  URI: ${MONGODB_URI}`);
        return true;
    } catch (error) {
        console.error('✗ MongoDB connection failed:', error.message);
        return false;
    }
}

/**
 * Test MongoDB connection
 */
async function testConnection() {
    try {
        if (mongoose.connection.readyState === 1) {
            console.log('MongoDB connection is active');
            return true;
        }
        return await connect();
    } catch (error) {
        console.error('MongoDB connection test failed:', error.message);
        return false;
    }
}

/**
 * Save SNMP metrics
 */
async function saveMetrics(metricsData) {
    try {
        const metrics = new SNMPMetrics(metricsData);
        await metrics.save();
        console.log(`✓ Saved SNMP metrics for ${metricsData.container}`);
        return metrics;
    } catch (error) {
        console.error('✗ Failed to save metrics:', error.message);
        throw error;
    }
}

/**
 * Get latest metrics for a container
 */
async function getLatestMetrics(container) {
    try {
        const metrics = await SNMPMetrics
            .findOne({ container })
            .sort({ timestamp: -1 })
            .lean();

        return metrics;
    } catch (error) {
        console.error('✗ Failed to get latest metrics:', error.message);
        throw error;
    }
}

/**
 * Get all latest metrics (one per container)
 */
async function getAllLatestMetrics() {
    try {
        const containers = ['c01', 'c02', 'c03', 'c04', 'c05'];
        const results = [];

        for (const container of containers) {
            const metrics = await getLatestMetrics(container);
            if (metrics) {
                results.push(metrics);
            }
        }

        return results;
    } catch (error) {
        console.error('✗ Failed to get all latest metrics:', error.message);
        throw error;
    }
}

/**
 * Get metrics history for a container
 */
async function getMetricsHistory(container, limit = 100) {
    try {
        const metrics = await SNMPMetrics
            .find({ container })
            .sort({ timestamp: -1 })
            .limit(limit)
            .lean();

        return metrics;
    } catch (error) {
        console.error('✗ Failed to get metrics history:', error.message);
        throw error;
    }
}

/**
 * Get metrics for time range
 */
async function getMetricsByTimeRange(container, startTime, endTime) {
    try {
        const metrics = await SNMPMetrics
            .find({
                container,
                timestamp: {
                    $gte: new Date(startTime),
                    $lte: new Date(endTime)
                }
            })
            .sort({ timestamp: 1 })
            .lean();

        return metrics;
    } catch (error) {
        console.error('✗ Failed to get metrics by time range:', error.message);
        throw error;
    }
}

/**
 * Delete old metrics (cleanup)
 */
async function deleteOldMetrics(daysToKeep = 30) {
    try {
        const cutoffDate = new Date();
        cutoffDate.setDate(cutoffDate.getDate() - daysToKeep);

        const result = await SNMPMetrics.deleteMany({
            timestamp: { $lt: cutoffDate }
        });

        console.log(`✓ Deleted ${result.deletedCount} old metrics (older than ${daysToKeep} days)`);
        return result.deletedCount;
    } catch (error) {
        console.error('✗ Failed to delete old metrics:', error.message);
        throw error;
    }
}

/**
 * Get statistics
 */
async function getStats() {
    try {
        const totalCount = await SNMPMetrics.countDocuments();
        const containers = await SNMPMetrics.distinct('container');

        return {
            totalMetrics: totalCount,
            containers: containers.length,
            containerList: containers
        };
    } catch (error) {
        console.error('✗ Failed to get stats:', error.message);
        throw error;
    }
}

/**
 * Close MongoDB connection
 */
async function close() {
    await mongoose.connection.close();
    console.log('MongoDB connection closed');
}

module.exports = {
    connect,
    testConnection,
    saveMetrics,
    getLatestMetrics,
    getAllLatestMetrics,
    getMetricsHistory,
    getMetricsByTimeRange,
    deleteOldMetrics,
    getStats,
    close,
    SNMPMetrics
};
