#!/bin/bash

echo "=========================================="
echo "  Environment Setup Using /opt/software"
echo "=========================================="

# This script sets up environment variables and symlinks
# to use the pre-installed software in /opt/software

setup_container() {
    local container=$1
    echo ""
    echo "[$container] Setting up environment..."

    docker exec $container bash -c '
        # Create environment setup file
        cat > /etc/profile.d/java-env.sh <<EOF
# Java Environment
export JAVA_HOME=/opt/software/jdk-17.0.2
export PATH=\$JAVA_HOME/bin:\$PATH

# Maven
export MAVEN_HOME=/opt/software/apache-maven-3.8.5
export PATH=\$MAVEN_HOME/bin:\$PATH

# Ant
export ANT_HOME=/opt/software/apache-ant-1.10.12
export PATH=\$ANT_HOME/bin:\$PATH
EOF

        # Make it executable
        chmod +x /etc/profile.d/java-env.sh

        # Add to /etc/bash.bashrc for non-login shells
        if ! grep -q "java-env.sh" /etc/bash.bashrc 2>/dev/null; then
            echo "" >> /etc/bash.bashrc
            echo "# Source Java environment" >> /etc/bash.bashrc
            echo "if [ -f /etc/profile.d/java-env.sh ]; then" >> /etc/bash.bashrc
            echo "    . /etc/profile.d/java-env.sh" >> /etc/bash.bashrc
            echo "fi" >> /etc/bash.bashrc
        fi

        # Source it for current session
        . /etc/profile.d/java-env.sh

        # Verify installations
        echo "Java version:"
        java -version 2>&1 | head -1
		
        echo "Maven version:"
        mvn -version 2>&1 | head -1

        echo "✓ Environment configured"
    '
}

# Setup Java containers (C01, C02, C03, C04, C05)
for container in c01 c02 c03 c04 c05; do
    setup_container $container
done

# Setup TomEE for C02, C03
echo ""
echo "[Phase 2] Setting up TomEE symlinks..."
for container in c02 c03; do
    echo "  → $container"
    docker exec $container bash -c '
        # Create symlink to TomEE
	ln -sf /opt/software/apache-tomee-plume-9.0.0-M7 /opt/tomee

        # Set CATALINA_HOME
        echo "export CATALINA_HOME=/opt/tomee" >> /etc/profile.d/java-env.sh
        echo "export TOMEE_HOME=/opt/tomee" >> /etc/profile.d/java-env.sh

        # Add to /etc/bash.bashrc for non-login shells (if not already there)
        if ! grep -q "java-env.sh" /etc/bash.bashrc 2>/dev/null; then
            echo "" >> /etc/bash.bashrc
            echo "# Source Java environment" >> /etc/bash.bashrc
            echo "if [ -f /etc/profile.d/java-env.sh ]; then" >> /etc/bash.bashrc
            echo "    . /etc/profile.d/java-env.sh" >> /etc/bash.bashrc
            echo "fi" >> /etc/bash.bashrc
        fi

        echo "✓ TomEE linked at /opt/tomee"
    '
done

# Setup Node.js for C06
echo ""
echo "[Phase 3] Setting up Node.js (C06)..."
docker exec c06 bash -c '
    # Create environment file for Node.js
    cat > /etc/profile.d/node-env.sh <<EOF
# Node.js Environment
export NODE_HOME=/opt/software/node-v18.18.0-linux-x64
export PATH=\$NODE_HOME/bin:\$PATH
EOF

    chmod +x /etc/profile.d/node-env.sh

    # Add to /etc/bash.bashrc for non-login shells
    if ! grep -q "node-env.sh" /etc/bash.bashrc 2>/dev/null; then
        echo "" >> /etc/bash.bashrc
        echo "# Source Node.js environment" >> /etc/bash.bashrc
        echo "if [ -f /etc/profile.d/node-env.sh ]; then" >> /etc/bash.bashrc
        echo "    . /etc/profile.d/node-env.sh" >> /etc/bash.bashrc
        echo "fi" >> /etc/bash.bashrc
    fi

    . /etc/profile.d/node-env.sh

    # Create symlink
    ln -sf /opt/software/node-v18.18.0-linux-x64 /opt/node

    echo "Node.js version:"
    node --version
    echo "npm version:"
    npm --version

    echo "✓ Node.js configured"
'

# Install MySQL and MongoDB on C06
echo ""
echo "[Phase 4] Installing MySQL and MongoDB (C06)..."
docker exec c06 bash -c '
    export DEBIAN_FRONTEND=noninteractive

    # Install MySQL
    echo "→ Installing MySQL 8.0..."
    apt-get update -qq
    apt-get install -y -qq mysql-server

    # Install MongoDB
    echo "→ Installing MongoDB 6.0..."
    wget -qO - https://www.mongodb.org/static/pgp/server-6.0.asc | apt-key add -
    echo "deb [ arch=amd64,arm64 ] https://repo.mongodb.org/apt/ubuntu focal/mongodb-org/6.0 multiverse" | tee /etc/apt/sources.list.d/mongodb-org-6.0.list
    apt-get update -qq
    apt-get install -y -qq mongodb-org

    echo "✓ Databases installed"
'

# Install SNMP on C01-C05
echo ""
echo "[Phase 5] Installing SNMP daemons (C01-C05)..."
for container in c01 c02 c03 c04 c05; do
    echo "  → $container"
    docker exec $container bash -c '
        export DEBIAN_FRONTEND=noninteractive
        apt-get update -qq 2>/dev/null
        apt-get install -y -qq snmpd snmp 2>/dev/null

        # Configure SNMP to listen on all interfaces
        sed -i "s/agentaddress  127.0.0.1/agentaddress  0.0.0.0/" /etc/snmp/snmpd.conf 2>/dev/null || true
        echo "rocommunity public" >> /etc/snmp/snmpd.conf

        # Start SNMP daemon
        service snmpd start 2>/dev/null || true

        echo "✓ SNMP configured"
    ' 2>&1 | grep "✓"
done

echo ""
echo "=========================================="
echo "✓ Environment setup complete!"
echo "=========================================="
echo ""
echo "Software Versions:"
docker exec c01 bash -c ". /etc/profile.d/java-env.sh && java -version 2>&1 | head -1"
docker exec c01 bash -c ". /etc/profile.d/java-env.sh && mvn -version 2>&1 | head -1"
docker exec c06 bash -c ". /etc/profile.d/node-env.sh && node --version"
echo ""
echo "TomEE: /opt/software/apache-tomee-plume-9.0.0-M7"
echo ""
echo "Next Steps:"
echo "  1. Build and run applications"
echo "  2. Each startup script will source the environment automatically"
echo "=========================================="
