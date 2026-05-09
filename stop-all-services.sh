#!/bin/bash

echo "=========================================="
echo "  Stopping All Services"
echo "=========================================="

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
BLUE='\033[0;34m'
NC='\033[0m'

echo -e "${BLUE}Stopping all Docker containers...${NC}"

docker stop c01 c02 c03 c04 c05 c06 2>/dev/null

if [ $? -eq 0 ]; then
    echo -e "${GREEN}✓ All containers stopped${NC}"
else
    echo -e "${RED}✗ Some containers may not have stopped${NC}"
fi

echo -e "${BLUE}Removing all Docker containers...${NC}"

docker rm c01 c02 c03 c04 c05 c06

if [ $? -eq 0 ]; then
    echo -e "${GREEN}✓ All containers removed${NC}"
else
    echo -e "${RED}✗ Some containers may not have removed${NC}"
fi

echo -e "${BLUE}Removing network...${NC}"

docker network rm zoomable-net

if [ $? -eq 0 ]; then
    echo -e "${GREEN}✓ Network removed${NC}"
else
    echo -e "${RED}✗ Network cannot be removed${NC}"
fi
