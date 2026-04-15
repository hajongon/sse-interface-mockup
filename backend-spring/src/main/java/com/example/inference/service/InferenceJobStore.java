package com.example.inference.service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class InferenceJobStore {

    // Minimal in-memory session store for the orchestration layer.
    private final Map<String, InferenceJobSession> jobs = new ConcurrentHashMap<>();

    public void save(InferenceJobSession session) {
        jobs.put(session.getJobId(), session);
    }

    public Optional<InferenceJobSession> find(String jobId) {
        return Optional.ofNullable(jobs.get(jobId));
    }

    public void remove(String jobId) {
        jobs.remove(jobId);
    }
}
