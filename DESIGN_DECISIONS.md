# Design Decisions

This document outlines the major technical decisions made during the construction of the Typeahead MVP.

## 1. Programming Language & Framework
**Decision:** Java 17 & Spring Boot
**Reasoning:** Spring Boot provides a robust, production-ready embedded web server (Tomcat) out of the box. Java's rich standard library `java.util.concurrent` makes simulating complex distributed concepts (like thread-safe batch writing and lock-free metric tracking) easy to implement safely in memory.

## 2. In-Memory Data Store vs. External Database
**Decision:** `ConcurrentHashMap` Simulation
**Reasoning:** Since this is an MVP meant to demonstrate architectural concepts, spinning up an external MongoDB/Redis instance adds operational overhead. We simulated a database using thread-safe maps. A `ConcurrentHashMap` simulates the persistent store, while distinct `ConcurrentHashMap` instances simulate distributed Cache Nodes.

## 3. Recency-Aware Ranking
**Decision:** Exponential Decay Algorithm
**Reasoning:** To satisfy the requirement for trending searches, sorting strictly by "all-time popularity" is insufficient because legacy queries (like "iphone") have insurmountable lead scores. 
We implemented a dual-score system:
`Score = (log10(AllTimeHits + 1) * 10) + (RecentActivity * 500)`
Recent activity is decayed by 10% every 5 seconds. This allows flash-trends to temporarily overtake all-time popular searches.

## 4. O(1) Latency Monitoring
**Decision:** `ArrayBlockingQueue` for Metrics
**Reasoning:** Initially, tracking the last 1,000 request latencies used a `ConcurrentLinkedQueue`. However, polling the `.size()` of a linked queue is an $O(N)$ operation, causing CPU overhead on every single user keystroke. We migrated to an `ArrayBlockingQueue(1000)` which enforces fixed capacity atomically, maintaining an $O(1)$ time complexity for metric generation.

## 5. Front-End Vanilla UI
**Decision:** No Frameworks (Vanilla HTML/CSS/JS)
**Reasoning:** For a search bar, a bulky frontend framework (like React or Angular) is overkill and increases the initial load payload. A single `index.html` file using native Fetch APIs, CSS Variables, and JS Debouncing keeps the payload tiny and the UI instantaneous.
