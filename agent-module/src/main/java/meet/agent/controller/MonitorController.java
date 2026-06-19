package meet.agent.controller;

import meet.agent.monitor.MonitorMetrics;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 监控数据 API：为前端监控页面提供实时指标。
 */
@RestController
@RequestMapping("/agent/monitor")
public class MonitorController {

    @Autowired
    private MonitorMetrics monitorMetrics;

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> data = new HashMap<>();

        // 总体统计
        data.put("totalRequests", monitorMetrics.getTotalRequests());
        data.put("successRequests", monitorMetrics.getSuccessRequests());
        data.put("failedRequests", monitorMetrics.getFailedRequests());
        data.put("blockedRequests", monitorMetrics.getBlockedRequests());

        long total = monitorMetrics.getTotalRequests();
        data.put("successRate", total == 0 ? 0 : Math.round(monitorMetrics.getSuccessRequests() * 1000.0 / total) / 10.0);

        // 接口分布
        data.put("endpointCounters", monitorMetrics.getEndpointCounters());
        data.put("endpointErrors", monitorMetrics.getEndpointErrors());

        // 延迟统计
        MonitorMetrics.LatencyStats latency = monitorMetrics.getLatencyStats();
        Map<String, Object> latencyMap = new HashMap<>();
        latencyMap.put("avg", latency.avg);
        latencyMap.put("p50", latency.p50);
        latencyMap.put("p95", latency.p95);
        latencyMap.put("p99", latency.p99);
        latencyMap.put("count", latency.count);
        data.put("latency", latencyMap);

        // ReAct 统计
        data.put("avgReactSteps", Math.round(monitorMetrics.getAvgReactSteps() * 10) / 10.0);

        // Guardrails 统计
        data.put("inputBlocked", monitorMetrics.getInputBlocked());
        data.put("outputFiltered", monitorMetrics.getOutputFiltered());

        // 模型调用分布
        data.put("providerCounters", monitorMetrics.getProviderCounters());

        return data;
    }
}
