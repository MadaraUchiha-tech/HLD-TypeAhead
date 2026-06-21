#!/bin/bash
echo "================================================"
echo "Testing Trending Searches & Batch Writes"
echo "================================================"

TEST_QUERY="test_auto_query_$RANDOM"
echo "Target Query: $TEST_QUERY"
echo "Submitting 50 searches for the new query..."

# Submit 50 identical searches
for i in {1..50}; do
    curl -s -X POST -H "Content-Type: application/json" -d "{\"query\":\"$TEST_QUERY\"}" "http://localhost:8080/api/search" > /dev/null &
done

# Wait for background curls
wait

echo "Searches queued! Waiting 6 seconds for the batch writer to flush (runs every 5s)..."
sleep 6

echo -e "\nFetching Trending Searches API..."
RESULT=$(curl -s "http://localhost:8080/api/trending" | grep -o "\"query\":\"$TEST_QUERY\"")

if [ -n "$RESULT" ]; then
    echo "✅ SUCCESS! Found '$TEST_QUERY' in the trending list."
    echo "Batch writing successfully aggregated the queries and updated the top ranks."
else
    echo "❌ FAILED! Could not find '$TEST_QUERY' in the trending list."
fi

echo -e "\nDone!"
