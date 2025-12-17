package com.pump.api;

import com.pump.entity.TestSession;
import com.pump.trade.AnalysisService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/analysis")
@RequiredArgsConstructor
public class AnalysisController {

    private final AnalysisService analysisService;

    @GetMapping("/sessions")
    public List<TestSession> getSessions() {
        return analysisService.getAllSessions();
    }

    @PostMapping("/sessions/new")
    public TestSession startNewSession(@RequestParam(required = false) String name) {
        return analysisService.startNewSession(name);
    }

    @GetMapping("/stats/{batchId}")
    public AnalysisService.BatchAnalysisResult getBatchStats(@PathVariable Long batchId) {
        return analysisService.analyzeBatch(batchId);
    }

    @GetMapping("/current")
    public Long getCurrentBatchId() {
        return analysisService.getCurrentBatchId();
    }
}

