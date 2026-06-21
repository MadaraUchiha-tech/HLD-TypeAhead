# System Architecture

This document describes the flow of data through the Typeahead system.

## High-Level Flow

1. **Client Interface:** A user types characters into the search bar. The client-side JavaScript debounces the input (300ms) to prevent network flooding and sends a `GET /api/suggest?q=prefix` request.
2. **API Gateway (Controller):** `TypeaheadController` receives the request and immediately starts a latency timer.
3. **Consistent Hash Router:** `TypeaheadService` takes the prefix string, computes an MD5 Hash, and locates the responsible Cache Node on the Hash Ring (which consists of 3 physical nodes spread across 100 virtual nodes).
4. **Cache Layer:** 
    - **Hit:** If the prefix is present in the responsible Cache Node, the top 10 suggestions are immediately returned.
    - **Miss:** If the prefix is missing, the system falls back to the "Database Layer", executes a full scan to generate the top 10 list based on the Scoring Algorithm, populates the Cache Node, and returns the result.
5. **Search Submission:** When a user hits `Enter`, a `POST /api/search` is fired.
6. **Batch Aggregation:** Instead of hitting the database instantly, the search query is added to a thread-safe `ConcurrentHashMap` batch queue.
7. **Asynchronous Flush:** Every 5 seconds, a background scheduled task wakes up, flushes the batch queue to the primary Database, updates the Recency Activity map, and invalidates the cached prefixes affected by the new counts.

## Architecture Diagram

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
    BatchWorker -->|Invalidate| CacheA
```

## The Hash Ring Algorithm
The `ConsistentHashRouter` uses an MD5 cryptographic hash function. During initialization, it generates 100 virtual nodes for every physical node (e.g., `CacheNode-A-VNode-1`). These virtual nodes are placed on a circular `TreeMap`. When a prefix query arrives, it is hashed, and `treeMap.tailMap(hash)` is used to find the next nearest node clockwise on the ring.
