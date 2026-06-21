#!/bin/bash
echo "================================================"
echo "Testing Consistent Hashing"
echo "================================================"

echo -e "\n1) Querying prefix 'iphone'..."
curl -s "http://localhost:8080/api/suggest?q=iphone" | grep -o '"responsibleNode":"[^"]*"'

echo -e "\n2) Querying prefix 'macbook'..."
curl -s "http://localhost:8080/api/suggest?q=macbook" | grep -o '"responsibleNode":"[^"]*"'

echo -e "\n3) Querying prefix 'java'..."
curl -s "http://localhost:8080/api/suggest?q=java" | grep -o '"responsibleNode":"[^"]*"'

echo -e "\n4) Querying prefix 'iphone' again (verifying deterministic routing)..."
curl -s "http://localhost:8080/api/suggest?q=iphone" | grep -o '"responsibleNode":"[^"]*"'

echo -e "\nDone!"
