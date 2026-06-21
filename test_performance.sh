#!/bin/bash
echo "================================================"
echo "Testing Performance & Latency"
echo "================================================"

echo "Sending 200 concurrent requests to the API..."

# Send requests in background
for i in {1..100}; do
    curl -s "http://localhost:8080/api/suggest?q=iphone" > /dev/null &
    curl -s "http://localhost:8080/api/suggest?q=java" > /dev/null &
done

# Wait for all background requests to finish
wait

echo "Load test complete!"
echo -e "\nFetching metrics from the server:"
curl -s "http://localhost:8080/api/metrics" | grep -oE '"p95LatencyMs":[0-9]+|"avgLatencyMs":[0-9]+|"cacheHitRate":"[^"]*"|"cacheMissRate":"[^"]*"'

echo -e "\nDone!"
