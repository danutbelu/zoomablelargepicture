#!/bin/bash
#
# Start Frontend HTTP Server
#

echo "=========================================="
echo "  Starting Frontend Web Server"
echo "=========================================="
echo ""
echo "The frontend will be available at:"
echo "  http://localhost:8000"
echo ""
echo "Make sure the backend is running first:"
echo "  cd .. && ./start-all-services.sh"
echo ""
echo "Press Ctrl+C to stop the server"
echo ""
echo "=========================================="
echo ""

cd "$(dirname "$0")"
python3 -m http.server 8000
