package com.example.demo;

import org.springframework.stereotype.Service;
import jakarta.annotation.PostConstruct;

import java.io.BufferedReader;
import java.io.FileReader;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
@Service
public class TypeaheadService {

    // Primary data store (In-memory for MVP)
    private final ConcurrentHashMap<String, Long> database = new ConcurrentHashMap<>();
    
    // Batch writing buffer
    private final ConcurrentLinkedQueue<String> writeBuffer = new ConcurrentLinkedQueue<>();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    
    // Distributed cache simulation
    private final ConsistentHashRouter cacheRouter;
    private final Map<String, Map<String, List<Map<String, Object>>>> cacheNodes = new HashMap<>();

    // Metrics
    private final AtomicLong cacheHits = new AtomicLong(0);
    private final AtomicLong cacheMisses = new AtomicLong(0);
    private final AtomicLong dbReads = new AtomicLong(0);
    private final AtomicLong dbWrites = new AtomicLong(0);
    private final ArrayBlockingQueue<Long> recentLatencies = new ArrayBlockingQueue<>(1000);
    
    // Recency tracking for enhanced ranking
    private final ConcurrentHashMap<String, Double> recentActivity = new ConcurrentHashMap<>();

    public TypeaheadService() {
        List<String> nodes = Arrays.asList("CacheNode-A", "CacheNode-B", "CacheNode-C");
        cacheRouter = new ConsistentHashRouter(nodes, 100); // 100 virtual nodes for better distribution
        for (String node : nodes) {
            cacheNodes.put(node, new ConcurrentHashMap<>());
        }

        // Start batch writer
        scheduler.scheduleAtFixedRate(this::flushBatch, 5, 5, TimeUnit.SECONDS);
    }

    @PostConstruct
    public void init() {
        // Load dataset.csv if exists
        try (BufferedReader br = new BufferedReader(new FileReader("dataset.csv"))) {
            String line = br.readLine(); // skip header
            while ((line = br.readLine()) != null) {
                String[] parts = line.split(",");
                if (parts.length == 2) {
                    database.put(parts[0], Long.parseLong(parts[1]));
                }
            }
            System.out.println("Loaded " + database.size() + " queries from dataset.");
        } catch (Exception e) {
            System.out.println("Dataset not found or error loading. Starting empty.");
            // seed basic data
            database.put("iphone", 100000L);
            database.put("iphone 15", 85000L);
            database.put("iphone charger", 60000L);
            database.put("java tutorial", 40000L);
        }
    }

    public Map<String, Object> getSuggestionsWithDebug(String prefix) {
        String cacheNodeId = cacheRouter.getNode(prefix);
        Map<String, List<Map<String, Object>>> nodeCache = cacheNodes.get(cacheNodeId);
        
        boolean hit = nodeCache.containsKey(prefix);
        List<Map<String, Object>> results;

        if (hit) {
            cacheHits.incrementAndGet();
            results = nodeCache.get(prefix); // Cache Hit
        } else {
            cacheMisses.incrementAndGet();
            dbReads.incrementAndGet(); // Full DB scan simulated
            // Cache Miss: Query "database"
            results = database.keySet().stream()
                    .filter(k -> k.startsWith(prefix))
                    .sorted((a, b) -> Double.compare(getScore(b), getScore(a)))
                    .limit(10)
                    .map(k -> {
                        Map<String, Object> map = new HashMap<>();
                        map.put("query", k);
                        map.put("count", database.get(k));
                        map.put("score", Math.round(getScore(k)));
                        return map;
                    })
                    .collect(Collectors.toList());

            // Update Cache
            nodeCache.put(prefix, results);
        }
        
        Map<String, Object> debugInfo = new HashMap<>();
        debugInfo.put("prefix", prefix);
        debugInfo.put("responsibleNode", cacheNodeId);
        debugInfo.put("status", hit ? "Hit" : "Miss");
        
        Map<String, Object> response = new HashMap<>();
        response.put("results", results);
        response.put("debug", debugInfo);
        
        return response;
    }

    public void submitSearch(String query) {
        // Add to batch write buffer
        writeBuffer.offer(query);
    }

    private void flushBatch() {
        if (writeBuffer.isEmpty()) return;

        Map<String, Long> batchCounts = new HashMap<>();
        String query;
        while ((query = writeBuffer.poll()) != null) {
            batchCounts.put(query, batchCounts.getOrDefault(query, 0L) + 1);
        }

        System.out.println("Flushing batch: " + batchCounts.size() + " unique queries.");
        dbWrites.addAndGet(batchCounts.size());
        
        // Decay recent activity by 10% every 5 seconds
        recentActivity.replaceAll((k, v) -> v * 0.9);
        recentActivity.values().removeIf(v -> v < 0.1);

        for (Map.Entry<String, Long> entry : batchCounts.entrySet()) {
            database.merge(entry.getKey(), entry.getValue(), Long::sum);
            recentActivity.merge(entry.getKey(), (double) entry.getValue(), Double::sum);
            invalidateCache(entry.getKey());
        }
    }

    private double getScore(String query) {
        long allTime = database.getOrDefault(query, 0L);
        double recent = recentActivity.getOrDefault(query, 0.0);
        // Base score is log of all-time popularity to flatten massive numbers,
        // plus a strong multiplier for recent activity.
        return (Math.log10(allTime + 1) * 10) + (recent * 500);
    }

    private void invalidateCache(String query) {
        // Simple invalidation: clear cache entries that this query might affect.
        // For MVP, we can clear prefix caches that match.
        // A better way is TTL or partial invalidation. For simplicity:
        for (Map<String, List<Map<String, Object>>> cache : cacheNodes.values()) {
            cache.keySet().removeIf(query::startsWith);
        }
    }

    public Map<String, Object> getCacheDebugInfo(String prefix) {
        String cacheNodeId = cacheRouter.getNode(prefix);
        boolean hit = cacheNodes.get(cacheNodeId).containsKey(prefix);
        
        Map<String, Object> info = new HashMap<>();
        info.put("prefix", prefix);
        info.put("responsibleNode", cacheNodeId);
        info.put("status", hit ? "Hit" : "Miss");
        return info;
    }

    public void recordLatency(long latencyMs) {
        if (!recentLatencies.offer(latencyMs)) {
            recentLatencies.poll();
            recentLatencies.offer(latencyMs);
        }
    }

    public Map<String, Object> getMetrics() {
        Map<String, Object> metrics = new HashMap<>();
        long hits = cacheHits.get();
        long misses = cacheMisses.get();
        long total = hits + misses;
        double hitRate = total == 0 ? 0 : (double) hits / total * 100;
        double missRate = total == 0 ? 0 : (double) misses / total * 100;

        metrics.put("cacheHits", hits);
        metrics.put("cacheMisses", misses);
        metrics.put("cacheHitRate", String.format("%.1f%%", hitRate));
        metrics.put("cacheMissRate", String.format("%.1f%%", missRate));
        metrics.put("dbReads", dbReads.get());
        metrics.put("dbWrites", dbWrites.get());

        List<Long> latencies = new ArrayList<>(recentLatencies);
        Collections.sort(latencies);
        long p95 = 0;
        long avg = 0;
        if (!latencies.isEmpty()) {
            int index = (int) Math.ceil(95 / 100.0 * latencies.size()) - 1;
            p95 = latencies.get(Math.max(0, index));
            avg = (long) latencies.stream().mapToLong(v -> v).average().orElse(0);
        }
        metrics.put("p95LatencyMs", p95);
        metrics.put("avgLatencyMs", avg);

        return metrics;
    }

    public List<Map<String, Object>> getTrending() {
        return database.keySet().stream()
                .sorted((a, b) -> Double.compare(getScore(b), getScore(a)))
                .limit(10)
                .map(k -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("query", k);
                    map.put("count", database.get(k));
                    map.put("score", Math.round(getScore(k)));
                    return map;
                })
                .collect(Collectors.toList());
    }

    // Consistent Hashing Helper
    static class ConsistentHashRouter {
        private final TreeMap<Long, String> ring = new TreeMap<>();
        private final int virtualNodes;

        public ConsistentHashRouter(List<String> nodes, int virtualNodes) {
            this.virtualNodes = virtualNodes;
            for (String node : nodes) {
                addNode(node);
            }
        }

        private void addNode(String node) {
            for (int i = 0; i < virtualNodes; i++) {
                ring.put(hash(node + "#" + i), node);
            }
        }

        public String getNode(String key) {
            if (ring.isEmpty()) return null;
            long hash = hash(key);
            Map.Entry<Long, String> entry = ring.ceilingEntry(hash);
            if (entry == null) {
                entry = ring.firstEntry();
            }
            return entry.getValue();
        }

        private long hash(String key) {
            try {
                MessageDigest md = MessageDigest.getInstance("MD5");
                byte[] digest = md.digest(key.getBytes());
                return ((long) (digest[3] & 0xFF) << 24) |
                       ((long) (digest[2] & 0xFF) << 16) |
                       ((long) (digest[1] & 0xFF) << 8) |
                       ((long) (digest[0] & 0xFF));
            } catch (NoSuchAlgorithmException e) {
                return key.hashCode();
            }
        }
    }
}
