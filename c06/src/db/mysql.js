/**
 * MySQL Database Connection
 */

const mysql = require('mysql2/promise');
require('dotenv').config();

const config = {
    host: process.env.MYSQL_HOST || 'localhost',
    port: parseInt(process.env.MYSQL_PORT) || 3306,
    user: process.env.MYSQL_USER || 'root',
    password: process.env.MYSQL_PASSWORD || '',
    database: process.env.MYSQL_DATABASE || 'zoomable_images',
    waitForConnections: true,
    connectionLimit: 10,
    queueLimit: 0,
    enableKeepAlive: true,
    keepAliveInitialDelay: 0
};

// Create connection pool
const pool = mysql.createPool(config);

/**
 * Test database connection
 */
async function testConnection() {
    try {
        const connection = await pool.getConnection();
        console.log('✓ MySQL connected successfully');
        console.log(`  Host: ${config.host}:${config.port}`);
        console.log(`  Database: ${config.database}`);
        connection.release();
        return true;
    } catch (error) {
        console.error('✗ MySQL connection failed:', error.message);
        return false;
    }
}

/**
 * Initialize database schema
 */
async function initializeSchema() {
    try {
        console.log('Initializing MySQL schema...');

        // Create database if not exists
        const connection = await pool.getConnection();

        await connection.query(`
            CREATE DATABASE IF NOT EXISTS ${config.database}
            CHARACTER SET utf8mb4
            COLLATE utf8mb4_unicode_ci
        `);

        await connection.query(`USE ${config.database}`);

        // Create images table
        await connection.query(`
            CREATE TABLE IF NOT EXISTS images (
                id INT AUTO_INCREMENT PRIMARY KEY,
                job_id VARCHAR(36) NOT NULL UNIQUE,
                original_name VARCHAR(255) DEFAULT NULL,
                operation VARCHAR(20) NOT NULL,
                zoom_percent INT NOT NULL,
                file_size BIGINT NOT NULL,
                processed_data LONGBLOB NOT NULL,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

                INDEX idx_job_id (job_id),
                INDEX idx_created_at (created_at),
                INDEX idx_operation (operation)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
        `);

        connection.release();
        console.log('✓ MySQL schema initialized');
        return true;
    } catch (error) {
        console.error('✗ Schema initialization failed:', error.message);
        return false;
    }
}

/**
 * Store processed image
 */
async function storeImage(jobId, imageData, operation, zoomPercent, originalName = null) {
    try {
        const fileSize = imageData.length;

        const [result] = await pool.query(
            `INSERT INTO images (job_id, original_name, operation, zoom_percent, file_size, processed_data)
             VALUES (?, ?, ?, ?, ?, ?)`,
            [jobId, originalName, operation, zoomPercent, fileSize, imageData]
        );

        console.log(`✓ Image stored: ID=${result.insertId}, JobID=${jobId}, Size=${fileSize} bytes`);
        return result.insertId;
    } catch (error) {
        console.error('✗ Failed to store image:', error.message);
        throw error;
    }
}

/**
 * Retrieve image by ID
 */
async function getImageById(imageId) {
    try {
        const [rows] = await pool.query(
            'SELECT * FROM images WHERE id = ?',
            [imageId]
        );

        if (rows.length === 0) {
            return null;
        }

        return rows[0];
    } catch (error) {
        console.error('✗ Failed to retrieve image:', error.message);
        throw error;
    }
}

/**
 * Retrieve image by job ID
 */
async function getImageByJobId(jobId) {
    try {
        const [rows] = await pool.query(
            'SELECT * FROM images WHERE job_id = ?',
            [jobId]
        );

        if (rows.length === 0) {
            return null;
        }

        return rows[0];
    } catch (error) {
        console.error('✗ Failed to retrieve image by job ID:', error.message);
        throw error;
    }
}

/**
 * Get recent images
 */
async function getRecentImages(limit = 10) {
    try {
        const [rows] = await pool.query(
            `SELECT id, job_id, original_name, operation, zoom_percent, file_size, created_at
             FROM images
             ORDER BY created_at DESC
             LIMIT ?`,
            [limit]
        );

        return rows;
    } catch (error) {
        console.error('✗ Failed to retrieve recent images:', error.message);
        throw error;
    }
}

/**
 * Get database statistics
 */
async function getStats() {
    try {
        const [countResult] = await pool.query('SELECT COUNT(*) as count FROM images');
        const [sizeResult] = await pool.query('SELECT SUM(file_size) as total_size FROM images');

        return {
            totalImages: countResult[0].count,
            totalSize: sizeResult[0].total_size || 0
        };
    } catch (error) {
        console.error('✗ Failed to get stats:', error.message);
        throw error;
    }
}

/**
 * Close connection pool
 */
async function close() {
    await pool.end();
    console.log('MySQL connection pool closed');
}

module.exports = {
    pool,
    testConnection,
    initializeSchema,
    storeImage,
    getImageById,
    getImageByJobId,
    getRecentImages,
    getStats,
    close
};
