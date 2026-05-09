/**
 * SNMP Collector Service
 * Periodically collects system metrics from containers C01-C05 via SNMP
 * and stores them in MongoDB
 */

const snmp = require('net-snmp');
const cron = require('node-cron');
const { SNMPMetrics } = require('../db/mongodb');

// ===================================
// SNMP Configuration
// ===================================

const CONTAINERS = ['c01', 'c02', 'c03', 'c04', 'c05'];
const SNMP_COMMUNITY = process.env.SNMP_COMMUNITY || 'public';
const SNMP_VERSION = snmp.Version2c;
const SNMP_TIMEOUT = 5000; // 5 seconds

// SNMP OIDs for system metrics
const OIDS = {
    sysDescr: '1.3.6.1.2.1.1.1.0',           // System description (OS name)
    sysUpTime: '1.3.6.1.2.1.1.3.0',          // System uptime (hundredths of a second)
    loadAverage1min: '1.3.6.1.4.1.2021.10.1.3.1',  // 1-minute load average
    memTotalReal: '1.3.6.1.4.1.2021.4.5.0',  // Total RAM (KB)
    memAvailReal: '1.3.6.1.4.1.2021.4.6.0',  // Available RAM (KB)
    memBuffer: '1.3.6.1.4.1.2021.4.14.0',    // Buffer memory (KB)
    memCached: '1.3.6.1.4.1.2021.4.15.0'     // Cached memory (KB)
};

// ===================================
// SNMP Collector Class
// ===================================

class SNMPCollector {
    constructor() {
        this.cronJob = null;
        this.isRunning = false;
    }

    /**
     * Start the SNMP collector
     */
    start() {
        if (this.isRunning) {
            console.log('SNMP Collector is already running');
            return;
        }

        console.log('========================================');
        console.log('  Starting SNMP Collector');
        console.log('========================================');
        console.log(`  Targets: ${CONTAINERS.join(', ')}`);
        console.log(`  Interval: 60 seconds`);
        console.log('========================================');

        // Collect immediately on startup
        this.collectAllMetrics();

        // Schedule collection every 60 seconds
        this.cronJob = cron.schedule('*/60 * * * * *', () => {
            this.collectAllMetrics();
        });

        this.isRunning = true;
        console.log('SNMP Collector started successfully');
    }

    /**
     * Stop the SNMP collector
     */
    stop() {
        if (this.cronJob) {
            this.cronJob.stop();
            this.cronJob = null;
        }

        this.isRunning = false;
        console.log('SNMP Collector stopped');
    }

    /**
     * Collect metrics from all containers
     */
    async collectAllMetrics() {
        console.log(`\n[${new Date().toISOString()}] Collecting SNMP metrics...`);

        const promises = CONTAINERS.map(container =>
            this.collectContainerMetrics(container)
        );

        const results = await Promise.allSettled(promises);

        let successCount = 0;
        let failureCount = 0;

        results.forEach((result, index) => {
            if (result.status === 'fulfilled') {
                successCount++;
            } else {
                failureCount++;
                console.error(`  ✗ ${CONTAINERS[index]}: ${result.reason}`);
            }
        });

        console.log(`  Collected: ${successCount} success, ${failureCount} failed`);
    }

    /**
     * Collect metrics from a single container
     */
    async collectContainerMetrics(container) {
        return new Promise((resolve, reject) => {
            const session = snmp.createSession(container, SNMP_COMMUNITY, {
                version: SNMP_VERSION,
                timeout: SNMP_TIMEOUT
            });

            const oids = Object.values(OIDS);

            session.get(oids, async (error, varbinds) => {
                session.close();

                if (error) {
                    reject(`SNMP error: ${error.message}`);
                    return;
                }

                try {
                    // Parse the response
                    const metrics = this.parseVarbinds(varbinds);

                    // Store in MongoDB
                    await this.storeMetrics(container, metrics);

                    console.log(`  ✓ ${container}: CPU=${metrics.cpuUsage.toFixed(2)}%, RAM=${metrics.ramUsagePercent.toFixed(1)}%`);
                    resolve(metrics);

                } catch (err) {
                    reject(`Parse error: ${err.message}`);
                }
            });
        });
    }

    /**
     * Parse SNMP varbinds into metrics object
     */
    parseVarbinds(varbinds) {
        const data = {};

        varbinds.forEach(varbind => {
            if (snmp.isVarbindError(varbind)) {
                console.warn(`  Varbind error: ${snmp.varbindError(varbind)}`);
                return;
            }

            const oid = varbind.oid;
            const value = varbind.value;

            // Map OID to metric name
            if (oid === OIDS.sysDescr) {
                data.sysDescr = value.toString();
            } else if (oid === OIDS.sysUpTime) {
                data.uptime = parseInt(value) / 100; // Convert to seconds
            } else if (oid === OIDS.loadAverage1min) {
                data.loadAverage = parseFloat(value);
            } else if (oid === OIDS.memTotalReal) {
                data.memTotal = parseInt(value);
            } else if (oid === OIDS.memAvailReal) {
                data.memAvail = parseInt(value);
            } else if (oid === OIDS.memBuffer) {
                data.memBuffer = parseInt(value);
            } else if (oid === OIDS.memCached) {
                data.memCached = parseInt(value);
            }
        });

        // Calculate derived metrics
        const osName = this.extractOsName(data.sysDescr);
        const ramTotal = data.memTotal || 0; // KB
        const ramFree = data.memAvail || 0; // KB
        const ramUsed = ramTotal - ramFree;
        const ramUsagePercent = ramTotal > 0 ? (ramUsed / ramTotal) * 100 : 0;

        // CPU usage approximation from load average
        // Assuming 1 CPU core, normalize to percentage
        const cpuUsage = Math.min((data.loadAverage || 0) * 100, 100);

        return {
            osName,
            cpuUsage,
            ramUsed: Math.round(ramUsed / 1024), // Convert to MB
            ramTotal: Math.round(ramTotal / 1024), // Convert to MB
            ramUsagePercent,
            uptime: Math.round(data.uptime || 0)
        };
    }

    /**
     * Extract OS name from sysDescr
     */
    extractOsName(sysDescr) {
        if (!sysDescr) return 'Unknown';

        const desc = sysDescr.toString();

        // Try to extract OS name from description
        if (desc.includes('Linux')) {
            // Extract distribution if available
            const match = desc.match(/(Ubuntu|Debian|CentOS|RedHat|Fedora)\s+[\d.]+/i);
            if (match) return match[0];
            return 'Linux';
        }

        if (desc.includes('Windows')) return 'Windows';
        if (desc.includes('Darwin') || desc.includes('macOS')) return 'macOS';

        // Return first 50 characters if no match
        return desc.substring(0, 50);
    }

    /**
     * Store metrics in MongoDB
     */
    async storeMetrics(container, metrics) {
        try {
            const record = new SNMPMetrics({
                container,
                hostname: container, // Use container name as hostname
                osName: metrics.osName,
                cpuUsage: metrics.cpuUsage,
                ramUsed: metrics.ramUsed,
                ramTotal: metrics.ramTotal,
                ramUsagePercent: metrics.ramUsagePercent,
                uptime: metrics.uptime,
                timestamp: new Date()
            });

            await record.save();

        } catch (error) {
            console.error(`  Failed to store metrics for ${container}:`, error.message);
            throw error;
        }
    }
}

// ===================================
// Export Singleton Instance
// ===================================

const snmpCollector = new SNMPCollector();

module.exports = snmpCollector;
