-- Zoomable Images Database Schema
-- MySQL 8.0+

-- Create database
CREATE DATABASE IF NOT EXISTS zoomable_images
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE zoomable_images;

-- Images table
CREATE TABLE IF NOT EXISTS images (
    id INT AUTO_INCREMENT PRIMARY KEY,
    job_id VARCHAR(36) NOT NULL UNIQUE,
    original_name VARCHAR(255) DEFAULT NULL,
    "operation" VARCHAR(20) NOT NULL,
    zoom_percent INT NOT NULL,
    file_size BIGINT NOT NULL,
    processed_data LONGBLOB NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    INDEX idx_job_id (job_id),
    INDEX idx_created_at (created_at),
    INDEX idx_operation (operation)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Add comment
ALTER TABLE images COMMENT = 'Stores processed BMP images as BLOBs';

-- Show table info
DESCRIBE images;
