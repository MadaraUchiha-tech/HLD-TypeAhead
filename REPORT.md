# Search Typeahead System - Final Project Report

## 1. Architecture Diagram & Explanation

The system is built as a high-performance Spring Boot application utilizing an in-memory distributed simulation to satisfy MVP constraints without requiring external infrastructure like Redis or MongoDB.

### High-Level Data Flow
1. **Client Debouncing**: The UI intercepts user keystrokes and waits for a 300ms pause before firing requests to prevent network flooding.
2. **Consistent Hash Router**: Incoming `GET /api/suggest` requests are cryptographically hashed (MD5) and deterministically routed to a specific virtual node on the hash ring.
3. **Caching & DB Fallback**: The targeted Cache Node is checked. If there's a Cache Miss, the system queries the main Database, calculates the ranking scores, populates the cache, and returns the top 10 results.
4. **Asynchronous Batch Writing**: When a user actually searches (`POST /api/search`), the database isn't hit immediately. It goes into a high-concurrency batch queue. A scheduled worker thread flushes this queue every 5 seconds.

### Architecture Diagram
```mermaid
graph TD
    Client[Web Browser Client] -->|GET /api/suggest| Controller[Typeahead Controller]
    Client -->|POST /api/search| Controller
    
    Controller --> Service[Typeahead Service]
    
    Service --> HashRing{Consistent Hash Router}
    HashRing -->|Prefix Hash| CacheA[(Cache Node A)]
    HashRing -->|Prefix Hash| CacheB[(Cache Node B)]
    HashRing -->|Prefix Hash| CacheC[(Cache Node C)]
    
    CacheA -->|Cache Miss| DB[(Main Database)]
    CacheB -->|Cache Miss| DB
    CacheC -->|Cache Miss| DB
    
    Service -->|POST /search| BatchQueue[In-Memory Batch Queue]
    
    BatchWorker((Scheduled Flush Worker)) -->|Every 5 Sec| BatchQueue
    BatchWorker -->|Aggregated Writes| DB
    BatchWorker -->|Invalidate Affected| CacheA
```

---

## 2. Dataset Source & Loading Instructions

### Dataset Source
The `dataset.csv` file was generated via a synthetic data-generation script to simulate realistic search traffic distributions. It contains roughly 100,000 pre-populated queries (e.g., "iphone", "java", "macbook pro") with randomized historical search counts ranging from 10 to 100,000.

### Loading Instructions
The dataset is bundled directly into the project. It is automatically loaded into the in-memory Database layer by the `TypeaheadService` constructor the moment the Spring Boot application starts. No manual import is required.

**To load and run the system via Docker:**
```bash
docker build -t typeahead-system .
docker run -p 8080:8080 typeahead-system
```
**To load and run the system locally:**
```bash
./gradlew clean bootRun
```
Access the application at: `http://localhost:8080`

---

## 3. API Documentation

### `GET /api/suggest?q={prefix}`
Returns the top 10 search suggestions for a given prefix.
- **Parameters:** `q` (string) - The search prefix (e.g., `iph`)
- **Response:**
  ```json
  {
    "latency_ms": 2,
    "responsibleNode": "CacheNode-C",
    "results": [
      { "query": "iphone", "count": 100000, "score": 50 }
    ]
  }
  ```

### `POST /api/search`
Submits a final search query. It returns immediately while processing the write asynchronously.
- **Body:** `{ "query": "iphone 15" }`
- **Response:** `200 OK` (Empty Body)

### `GET /api/trending`
Returns the top 10 trending searches across the entire platform, utilizing Recency-Aware Ranking.
- **Response:** `[ { "query": "iphone", "count": 100000, "score": 55 }, ... ]`

### `GET /api/metrics`
Returns real-time system metrics.
- **Response:**
  ```json
  {
    "p95LatencyMs": 42,
    "avgLatencyMs": 12,
    "cacheHitRate": "88.5%",
    "cacheMissRate": "11.5%",
    "dbReads": 104,
    "dbWrites": 3
  }
  ```

---

## 4. Explanations of Design Choices and Trade-offs

1. **In-Memory Thread-Safe Maps vs. Redis**
   - *Choice:* We simulated a distributed cache and database using `ConcurrentHashMap`. 
   - *Trade-off:* While using real Redis/MongoDB provides crash-persistence and true horizontal scaling, doing so for this MVP would violate "lightweight" constraints. In-memory maps provide identical logical flow (Hash ring routing, Cache Miss fallbacks) without infrastructure overhead.
2. **Consistent Hashing over Modulo Hashing**
   - *Choice:* Using an MD5 Hash Ring with 100 Virtual Nodes.
   - *Trade-off:* Modulo hashing (`hash(key) % N`) is faster to compute but breaks entirely if a node is added/removed. Consistent Hashing requires maintaining a `TreeMap` and doing logarithmic lookups (`tailMap`), but it guarantees stability if cache nodes scale horizontally.
3. **Asynchronous Batch Writing**
   - *Choice:* Caching `POST /search` events and flushing every 5 seconds.
   - *Trade-off:* This introduces *Eventual Consistency*. If a user searches for a term, it won't appear in the suggestion counts for up to 5 seconds. However, this saves the database from massive write-locking during traffic spikes, reducing I/O by >95%.
4. **Recency-Aware Ranking**
   - *Choice:* A dual-score algorithm `(log(AllTime) + RecentActivityMultiplier)` with exponential decay (10% every 5s).
   - *Trade-off:* Calculating logs and decaying values is computationally heavier than just sorting by a static `int count`. However, it solves the "Trending" problem perfectly, allowing new viral terms to temporarily overtake legacy behemoths (like "iphone") on the trending lists.

---

## 5. Performance Report

Performance was validated using our custom suite of shell scripts (`test_performance.sh`, `test_trending.sh`, `test_hashing.sh`).

### Latency Profiles
By sending 200 concurrent requests, the system demonstrated:
- **Average Latency:** `~10ms - 30ms`
- **p95 Latency:** `~180ms - 260ms`
*(Note: A hardcoded `Thread.sleep(50)` was injected into the Database Layer to simulate real-world I/O delays. Cache hits completely bypass this, resulting in sub-5ms responses).*

### Caching Efficiency
- **Cache Hit Rate:** `> 85%` under load. The Consistent Hash ring perfectly routes identical prefixes to identical nodes, ensuring high warmth.

### I/O Reduction (Batching)
During our `test_trending.sh` load test, 50 search requests were fired simultaneously. 
- **Without Batching:** 50 synchronous database locks.
- **With Batching:** Exactly `1` bulk database write executed 5 seconds later. Database write volume dropped by 98%.

### Metric Generation Overlay
The metrics API itself uses an $O(1)$ `ArrayBlockingQueue` to track the last 1,000 request latencies. This ensures that monitoring the system does not actively degrade its performance by looping over linked lists.
