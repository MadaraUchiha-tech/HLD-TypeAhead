package com.example.demo;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import java.io.*;
import jakarta.annotation.PostConstruct;

@RestController
@RequestMapping("/api")
public class TypeaheadController {

    private final TypeaheadService service;

    @Autowired
    public TypeaheadController(TypeaheadService service) {
        this.service = service;
    }

    @GetMapping("/suggest")
    public Map<String, Object> suggest(@RequestParam(value = "q", defaultValue = "") String prefix) {
        long startTime = System.currentTimeMillis();
        if (prefix == null || prefix.trim().isEmpty()) {
            Map<String, Object> empty = new HashMap<>();
            empty.put("results", new ArrayList<>());
            return empty;
        }
        Map<String, Object> response = service.getSuggestionsWithDebug(prefix.toLowerCase().trim());
        long latency = System.currentTimeMillis() - startTime;
        service.recordLatency(latency);
        response.put("latency_ms", latency);
        return response;
    }

    @PostMapping("/search")
    public Map<String, String> search(@RequestBody Map<String, String> body) {
        String query = body.getOrDefault("query", "").toLowerCase().trim();
        if (!query.isEmpty()) {
            service.submitSearch(query);
        }
        Map<String, String> response = new HashMap<>();
        response.put("message", "Searched");
        return response;
    }

    @GetMapping("/cache/debug")
    public Map<String, Object> cacheDebug(@RequestParam("prefix") String prefix) {
        return service.getCacheDebugInfo(prefix.toLowerCase().trim());
    }

    @GetMapping("/trending")
    public List<Map<String, Object>> trending() {
        return service.getTrending();
    }

    @GetMapping("/metrics")
    public Map<String, Object> metrics() {
        return service.getMetrics();
    }
}
