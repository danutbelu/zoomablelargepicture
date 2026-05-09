/**
 * Images API
 * Handles storage and retrieval of images processed
 */
const express = require('express');
const mysqldb = require('../db/mysql');
const multer = require('multer');

const router = express.Router();

const upload = multer({
    storage: multer.memoryStorage(),
    limits: 100 * 1024 * 1024 * 1024 //100 GB
});

/**
 * POST /api/images
 * Store image
 */
router.post('/', upload.single('image'), async (request, response) => {
    try {
        console.info('=== Received image upload request ===');

        // Check if the file was uploaded
        if (!request.file) {
            return response.status(400).json({
                error: 'No image file has been uploaded'
            });
        }

        // Get parameters
        const { jobId, operation, percent } = request.body;

        // Validate required parameters
        if (!jobId || !operation || !percent) {
            return response.status(400).json({
                error: 'Missing required parameters: jobId, operation, percent !'
            });
        }

        const zoomPercent = parseInt(percent);

        console.info(`JobID: ${jobId}, Operation: ${operation}, Percent: ${zoomPercent}`);
        console.info(`Image size: ${request.file.size} bytes`);

        // Store in MySQL
        const imageId = await mysqldb.storeImage(
            jobId,
            request.file.buffer,
            operation,
            zoomPercent,
            request.file.originalname
        );

        // Return success response
        response.status(201).json({
            success: true,
            imageId: imageId,
            jobId: jobId,
            size: request.file.size,
            downloadUrl: `/images/${imageId}`
        });

        console.log(`✓ Image stored successfully: ID=${imageId}`);

    } catch (error) {
        console.error(`✗ Failed to store image: ${error.message}`);
        response.status(500).json({
            error: 'Failed to store image',
            message: error.message
        });
    }
});

/**
 * GET /api/image/:imageId
 * Get processed image by id
 */
router.get('/:imageId', async (request, response) => {
    try {
        const imageId = parseInt(request.params.imageId);

        if (isNaN(imageId)) {
            return response.status(400).json({
                error: 'Invalid image ID provided'
            });
        }

        console.info(`Fetching image: ID=${imageId}`);

        // Retrieve from MySQL
        const image = await mysqldb.getImageById(imageId);

        if (!image) {
            return response.status(404).json({
                error: `The image with Id = ${imageId} was not found in the database.`
            });
        }

        // Set headers
        response.setHeader('Content-Type', 'image/bmp');
        response.setHeader('Content-Length', image.file_size);
        response.setHeader('Content-Disposition', `attachment; filename="${image.original_name.replace('.bmp', '') || 'image'}_${image.operation}_${image.zoom_percent}.bmp"`);

        // Send image data
        response.send(image.processed_data);

        console.log(`✓ Image sent: ID=${imageId}, Size=${image.file_size} bytes`);

    } catch (error) {
        console.error(`✗ Failed to retrieve image: ${error.message}`);
        response.status(500).json({
            error: 'Failed to retrieve image',
            message: error.message
        });
    }
});

/**
 * GET /api/images
 * Get the list of images
 */
router.get('/', async (request, response) => {
    try {
        console.info('Fetching images from database...');
        const limit = parseInt(request.query.limit) || 10;
        const images = await mysqldb.getRecentImages(limit);

        response.json({
            images: images,
            count: images.length
        });

    } catch (error) {
        console.error(`✗ Failed to get images: ${error.message}`);
        response.status(500).json({
            error: 'Failed to retrieve images',
            message: error.message
        });
    }
});

/**
 * GET /api/iamges/stats
 * Get database statistics
 */
router.get('/stats', async (_request, response) => {
    try {
        const stats = await mysqldb.getStats();

        response.json({
            ...stats,
            timestamp: new Date().toISOString()
        });

    } catch (error) {
        console.error(`✗ Failed to get stats: ${error.message}`);
        response.status(500).json({
            error: 'Failed to retrieve statistics',
            message: error.message
        });
    }
});

module.exports = router;
