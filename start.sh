#!/bin/bash

# Orchestra Startup Script
# Starts Backend (Spring Boot), Frontend (React), and OpenCode Server.

set -e

# Colors
GREEN='\033[0;32m'
BLUE='\033[0;34m'
RED='\033[0;31m'
NC='\033[0m' # No Color

echo -e "${BLUE}=== Starting Orchestra System ===${NC}"

# 1. Check Prerequisites
if ! command -v opencode &> /dev/null; then
    echo -e "${RED}Error: 'opencode' is not installed.${NC}"
    echo "Please install it: brew install opencode"
    exit 1
fi

if ! command -v java &> /dev/null; then
    echo -e "${RED}Error: 'java' is not installed.${NC}"
    exit 1
fi

if ! command -v npm &> /dev/null; then
    echo -e "${RED}Error: 'npm' is not installed.${NC}"
    exit 1
fi

# 2. Start OpenCode Server
echo -e "${GREEN}[OpenCode] Starting Server on port 3000...${NC}"
opencode serve --port 3000 &
OPENCODE_PID=$!

# 3. Start Backend
echo -e "${GREEN}[Backend] Starting Spring Boot on port 8080...${NC}"
./gradlew bootRun &
BACKEND_PID=$!

# 4. Start Frontend
echo -e "${GREEN}[Frontend] Starting React on port 5173...${NC}"
cd frontend
npm install # Ensure deps are there
npm run dev &
FRONTEND_PID=$!
cd ..

echo -e "${GREEN}=== All Services Started ===${NC}"
echo "OpenCode: http://localhost:3000"
echo "Backend:  http://localhost:8080"
echo "Frontend: http://localhost:5173"
echo -e "${BLUE}Press Ctrl+C to stop all services.${NC}"

# Cleanup function
cleanup() {
    echo -e "\n${RED}Stopping all services...${NC}"
    kill $OPENCODE_PID
    kill $BACKEND_PID
    kill $FRONTEND_PID
    exit
}

trap cleanup SIGINT

wait
