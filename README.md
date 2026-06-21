# Premium Search Typeahead System (MVP)

A high-performance, distributed-simulated Search Typeahead (Autocomplete) system built with Java and Spring Boot. This MVP demonstrates advanced system design principles including Consistent Hashing, Asynchronous Batch Writing, and Recency-Aware Ranking.

## Features
- **Lightning-Fast Autocomplete:** Sub-100ms p95 latency.
- **Recency-Aware Ranking (Bonus Feature):** Search suggestions are ranked not just by all-time popularity, but by a decaying score that heavily favors recently trending queries.
- **Distributed Caching (Consistent Hashing):** Implements a consistent hash ring with 100 virtual nodes to deterministically route prefix searches to specific cache shards.
- **Batch Processing:** User searches are placed in an asynchronous queue and flushed to the "database" every 5 seconds to reduce write loads.
- **Live Metrics UI:** Real-time monitoring of p95 Latency, Cache Hit Rates, and Database I/O directly on the homepage.
- **Premium Front-End:** A beautiful glassmorphism Light Theme UI built with Vanilla HTML/CSS/JS.

## Quick Start

### 1. Using Docker (Recommended)
You can run the entire system via Docker:
```bash
docker build -t typeahead-system .
docker run -p 8080:8080 typeahead-system
```

### 2. Running Locally (Gradle)
If you have Java 17 installed:
```bash
./gradlew clean bootRun
```

Visit **http://localhost:8080** in your browser.

## Running Tests
We provide three executable shell scripts to test the core requirements:
- `./test_hashing.sh` - Verifies that different queries route to different cache nodes deterministically.
- `./test_performance.sh` - Spams the server with 200 concurrent requests and outputs the resulting p95 latency metrics.
- `./test_trending.sh` - Submits a burst of new queries, waits for the batch writer to flush, and verifies the query has reached the "Trending" leaderboard via Recency-Aware Ranking.
