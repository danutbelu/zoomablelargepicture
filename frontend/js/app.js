/**
 * Main Application Logic
 * Handles file upload, form submission, and UI interactions
 */

// ===================================
// Global State
// ===================================

let currentFile = null;
let currentJobId = null;
let recentJobs = [];

// ===================================
// Initialization
// ===================================

document.addEventListener('DOMContentLoaded', () => {
    console.log('[App] Initializing application...');

    // Initialize WebSocket
    initWebSocket();

    // Setup event listeners
    setupEventListeners();

    // Load recent jobs from localStorage
    loadRecentJobs();

    console.log('[App] Application initialized');
});

// ===================================
// Event Listeners Setup
// ===================================

function setupEventListeners() {
    // File upload area
    const uploadArea = document.getElementById('uploadArea');
    const fileInput = document.getElementById('fileInput');
    const uploadPlaceholder = document.getElementById('uploadPlaceholder');

    // Click to upload
    uploadPlaceholder.addEventListener('click', () => {
        fileInput.click();
    });

    // File input change
    fileInput.addEventListener('change', (e) => {
        handleFileSelect(e.target.files[0]);
    });

    // Drag and drop
    uploadArea.addEventListener('dragover', (e) => {
        e.preventDefault();
        uploadArea.classList.add('dragover');
    });

    uploadArea.addEventListener('dragleave', () => {
        uploadArea.classList.remove('dragover');
    });

    uploadArea.addEventListener('drop', (e) => {
        e.preventDefault();
        uploadArea.classList.remove('dragover');
        handleFileSelect(e.dataTransfer.files[0]);
    });

    // Remove file button
    document.getElementById('removeFile').addEventListener('click', (e) => {
        e.stopPropagation();
        removeFile();
    });

    // Zoom percentage slider
    const zoomSlider = document.getElementById('zoomPercent');
    const percentDisplay = document.getElementById('percentDisplay');

    zoomSlider.addEventListener('input', (e) => {
        percentDisplay.textContent = e.target.value;
    });

    // Submit button
    document.getElementById('submitBtn').addEventListener('click', handleSubmit);

    // Download button
    document.getElementById('downloadBtn').addEventListener('click', handleDownload);

    // New job button
    document.getElementById('newJobBtn').addEventListener('click', resetForm);
}

// ===================================
// File Handling
// ===================================

function handleFileSelect(file) {
    if (!file) {
		return;
	}

    // Validate file type
    if (!CONFIG.ALLOWED_MIME_TYPES.includes(file.type)) {
        showToast('Please select a BMP image file', 'error');

        return;
    }

    // Store file
    currentFile = file;

    // Update UI
    displayFilePreview(file);

    // Enable submit button
    document.getElementById('submitBtn').disabled = false;

    console.log('[App] File selected:', file.name, `(${formatFileSize(file.size)})`);
}

function displayFilePreview(file) {
    const preview = document.getElementById('filePreview');
    const placeholder = document.getElementById('uploadPlaceholder');
    const previewImage = document.getElementById('previewImage');
    const fileName = document.getElementById('fileName');
    const fileSize = document.getElementById('fileSize');

    // Hide placeholder, show preview
    placeholder.style.display = 'none';
    preview.style.display = 'flex';

    // Set file info
    fileName.textContent = file.name;
    fileSize.textContent = formatFileSize(file.size);

    // Load image preview
    const reader = new FileReader();
    reader.onload = (e) => {
        previewImage.src = e.target.result;
    };
	
    reader.readAsDataURL(file);
}

function removeFile() {
    currentFile = null;

    // Update UI
    const preview = document.getElementById('filePreview');
    const placeholder = document.getElementById('uploadPlaceholder');

    preview.style.display = 'none';
    placeholder.style.display = 'block';

    // Disable submit button
    document.getElementById('submitBtn').disabled = true;

    // Clear file input
    document.getElementById('fileInput').value = '';

    console.log('[App] File removed');
}

// ===================================
// Form Submission
// ===================================

async function handleSubmit() {
    if (!currentFile) {
        showToast('Please select a file', 'error');

        return;
    }

    // Get form values
    const percent = parseInt(document.getElementById('zoomPercent').value);

    // Validate zoom percentage - prevent submission if 100% (no change)
    if (percent === 100) {
        showToast('Zoom percentage is 100% - no changes would be made. Please adjust the zoom slider.', 'error');
		
        return;
    }
	
	const operation = (percent > 100) ? "ZOOM_IN" : "ZOOM_OUT";		

    console.log('[App] Submitting job:', { operation, percent, file: currentFile.name });

    // Create FormData
    const formData = new FormData();
    formData.append('image', currentFile);
    formData.append('operation', operation);
    formData.append('percent', percent);

    // Show processing section
    showProcessingSection();

    try {
        // Upload to C01
        const response = await fetch(`${CONFIG.API_BASE_URL}${CONFIG.API_ENDPOINTS.UPLOAD}`, {
            method: 'POST',
            body: formData
        });

        if (!response.ok) {
            throw new Error(`HTTP ${response.status}: ${response.statusText}`);
        }

        const result = await response.json();
        console.log('[App] Upload successful:', result);

        // Store job ID
        currentJobId = result.jobId;
        document.getElementById('currentJobId').textContent = result.jobId;

        // Update progress
        updateProgressBar(20, 'Published to JMS Topic...');

        // Save to recent jobs
        saveJob({
            jobId: result.jobId,
            fileName: currentFile.name,
            operation: operation,
            percent: percent,
            timestamp: new Date().toISOString(),
            status: 'PROCESSING'
        });

        showToast('Image uploaded successfully', 'success');
    } catch (error) {
        console.error('[App] Upload failed:', error);
        handleJobFailure({ error: error.message });
        showToast('Upload failed: ' + error.message, 'error');
    }
}

// ===================================
// Progress Tracking
// ===================================

function showProcessingSection() {
    // Hide upload section
    document.getElementById('uploadSection').style.display = 'none';

    // Show status section
    const statusSection = document.getElementById('statusSection');
    statusSection.style.display = 'block';

    // Set badge to processing
    const badge = document.getElementById('jobBadge');
    badge.textContent = 'PROCESSING';
    badge.className = 'job-badge processing';

    // Reset steps
    document.querySelectorAll('.step').forEach(step => {
        step.classList.remove('active', 'completed', 'failed');
    });

    // Reset progress
    updateProgressBar(10, 'Uploading to C01...');
}

function updateProgressBar(percent, text) {
    const progressFill = document.getElementById('progressFill');
    const progressText = document.getElementById('progressText');

    progressFill.style.width = `${percent}%`;
    progressText.textContent = text;
}

// ===================================
// Job Completion Handlers
// ===================================

function handleJobSuccess(data) {
    console.log('[App] Job completed successfully:', data);

    // Update progress bar
    updateProgressBar(100, 'Processing complete!');

    // Update badge
    const badge = document.getElementById('jobBadge');
    badge.textContent = 'COMPLETED';
    badge.className = 'job-badge success';

    // Show download button
    const actionButtons = document.getElementById('actionButtons');
    actionButtons.style.display = 'grid';

    // Store download URL
    const downloadBtn = document.getElementById('downloadBtn');
    if (data.downloadUrl) {
        downloadBtn.dataset.url = data.downloadUrl;
    } else if (data.imageId) {
        downloadBtn.dataset.url = `${CONFIG.DOWNLOAD_BASE_URL}${CONFIG.DOWNLOAD_ENDPOINTS.IMAGE}/${data.imageId}`;
    }

    // Update job in recent jobs
    updateJobStatus(currentJobId, 'COMPLETED', data.imageId);

    showToast('Image processed successfully!', 'success');
}

function handleJobFailure(data) {
    console.error('[App] Job failed:', data);

    // Mark current step as failed
    document.querySelectorAll('.step.active').forEach(step => {
        step.classList.remove('active');
        step.classList.add('failed');
    });

    // Update badge
    const badge = document.getElementById('jobBadge');
    badge.textContent = 'FAILED';
    badge.className = 'job-badge failed';

    // Show error message
    const errorMessage = document.getElementById('errorMessage');
    const errorText = document.getElementById('errorText');
    errorText.textContent = data.error || data.message || 'An unknown error occurred';
    errorMessage.style.display = 'flex';

    // Show new job button
    document.getElementById('newJobBtn').style.display = 'block';

    // Update job in recent jobs
    updateJobStatus(currentJobId, 'FAILED');

    showToast('Processing failed', 'error');
}

function updateProcessingProgress(data) {
    // Update based on WebSocket message
    // This would be called from websocket.js
    console.log('[App] Progress update:', data);

    if (data.percent) {
        updateProgressBar(data.percent, data.message || 'Processing...');
    }
}

// ===================================
// Download Handler
// ===================================

function handleDownload() {
    const downloadBtn = document.getElementById('downloadBtn');
    const downloadUrl = downloadBtn.dataset.url;

    if (!downloadUrl) {
        showToast('Download URL not available', 'error');
        return;
    }

    console.log('[App] Downloading image from:', downloadUrl);

    // Create temporary link and trigger download
    const link = document.createElement('a');
    link.href = downloadUrl;
    link.download = `processed_${currentFile.name}`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);

    showToast('Download started', 'success');
}

// ===================================
// Recent Jobs Management
// ===================================

function loadRecentJobs() {
    const stored = localStorage.getItem('recentJobs');
    if (stored) {
        recentJobs = JSON.parse(stored);
        displayRecentJobs();
    }
}

function saveJob(job) {
    recentJobs.unshift(job);
    if (recentJobs.length > 10) {
        recentJobs = recentJobs.slice(0, 10);
    }
	
    localStorage.setItem('recentJobs', JSON.stringify(recentJobs));
    displayRecentJobs();
}

function updateJobStatus(jobId, status, imageId) {
    const job = recentJobs.find(j => j.jobId === jobId);
    if (job) {
        job.status = status;
        if (imageId) {
			job.imageId = imageId;
		}
		
        localStorage.setItem('recentJobs', JSON.stringify(recentJobs));
        displayRecentJobs();
    }
}

function displayRecentJobs() {
    const jobsList = document.getElementById('jobsList');

    if (recentJobs.length === 0) {
        jobsList.innerHTML = '<p class="empty-state">No jobs yet. Upload an image to get started!</p>';
		
        return;
    }

    jobsList.innerHTML = recentJobs.map(job => `
        <div class="job-item">
            <div class="job-item-info">
                <div class="job-item-title">${job.fileName}</div>
                <div class="job-item-meta">
                    ${job.operation} ${job.percent}% • ${formatDate(job.timestamp)} • ${job.status}
                </div>
            </div>
            ${job.status === 'COMPLETED' && job.imageId ? `
                <button class="job-item-action" onclick="downloadJobImage('${job.imageId}', '${job.fileName}')">
                    Download
                </button>
            ` : ''}
        </div>
    `).join('');
}

function downloadJobImage(imageId, fileName) {
    const downloadUrl = `${CONFIG.DOWNLOAD_BASE_URL}${CONFIG.DOWNLOAD_ENDPOINTS.IMAGE}/${imageId}`;
    const link = document.createElement('a');
    link.href = downloadUrl;
    link.download = `processed_${fileName}`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
}

// ===================================
// Form Reset
// ===================================

function resetForm() {
    // Clear current file
    removeFile();

    // Reset form
    document.getElementById('zoomPercent').value = 100;
    document.getElementById('percentDisplay').textContent = '100';

    // Hide status section
    document.getElementById('statusSection').style.display = 'none';

    // Show upload section
    document.getElementById('uploadSection').style.display = 'block';

    // Hide action buttons
    document.getElementById('actionButtons').style.display = 'none';

    // Hide error message
    document.getElementById('errorMessage').style.display = 'none';

    // Clear job ID
    currentJobId = null;

    console.log('[App] Form reset');
}

// ===================================
// Toast Notifications
// ===================================

function showToast(message, type = 'info') {
    const container = document.getElementById('toastContainer');
    const toast = document.createElement('div');
    toast.className = `toast ${type}`;
    toast.textContent = message;

    container.appendChild(toast);

    // Auto-remove after duration
    setTimeout(() => {
        toast.style.opacity = '0';
        setTimeout(() => {
            container.removeChild(toast);
        }, 300);
    }, CONFIG.TOAST_DURATION);
}

// ===================================
// Utility Functions
// ===================================

function formatFileSize(bytes) {
    if (bytes === 0) {
		return '0 Bytes';
	}

    const k = 1024;
    const sizes = ['Bytes', 'KB', 'MB', 'GB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));

    return Math.round(bytes / Math.pow(k, i) * 100) / 100 + ' ' + sizes[i];
}

function formatDate(dateString) {
    const date = new Date(dateString);
    const now = new Date();
    const diff = now - date;

    // Less than 1 minute
    if (diff < 60000) {
        return 'Just now';
    }

    // Less than 1 hour
    if (diff < 3600000) {
        const minutes = Math.floor(diff / 60000);
        return `${minutes} minute${minutes > 1 ? 's' : ''} ago`;
    }

    // Less than 1 day
    if (diff < 86400000) {
        const hours = Math.floor(diff / 3600000);
        return `${hours} hour${hours > 1 ? 's' : ''} ago`;
    }

    // Format as date
    return date.toLocaleDateString() + ' ' + date.toLocaleTimeString();
}

// Make functions available globally for onclick handlers
window.downloadJobImage = downloadJobImage;
window.handleJobSuccess = handleJobSuccess;
window.handleJobFailure = handleJobFailure;
window.updateProcessingProgress = updateProcessingProgress;
