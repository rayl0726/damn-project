package meet.agent.monitor;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * 监控指标收集器。
 * <p>
 * 同时维护内存统计（供前端监控页面实时展示）
 * 和 Micrometer 指标（供 Prometheus 抓取持久化）。
 * <p>
 * 内存统计采用无锁数据结构保证高并发性能；
 * Micrometer 指标通过 {@link MeterRegistry} 自动输出到 /actuator/prometheus。
 * <p>
 * <b>阶段监控（Phase Metrics）</b>：
 * 按 RED 方法论拆解每个请求的生命周期：
 * <pre>
 * Guardrails 输入校验 → Prompt 组装 → LLM 调用 → Guardrails 输出过滤
 * </pre>
 * 每个阶段独立计时，出现问题时可快速定位瓶颈。
 */
@Component
public class MonitorMetrics {

    @Autowired
    private MeterRegistry meterRegistry;

    // ---- Micrometer 指标 ----
    private Counter requestCounter;
    private Counter blockedCounter;
    private Counter outputFilteredCounter;
    private Counter reactStepsCounter;
    private Counter reactCallsCounter;
    private Timer requestTimer;
    private DistributionSummary latencySummary;

    // ---- 阶段监控 Timer（按 stage tag 区分） ----
    private Timer stageTimer;
    private Counter stageSuccessCounter;
    private Counter stageFailCounter;
    private Timer llmCallTimer;
    private Counter llmCallTotalCounter;
    private Counter llmCallSuccessCounter;
    private Counter llmCallFailCounter;

    // ---- 内存统计（供前端页面使用） ----
    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong successRequests = new AtomicLong(0);
    private final AtomicLong failedRequests = new AtomicLong(0);
    private final AtomicLong blockedRequests = new AtomicLong(0);

    private final ConcurrentHashMap<String, LongAdder> endpointCounters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> endpointErrors = new ConcurrentHashMap<>();

    private final List<Long> latencies = Collections.synchronizedList(new ArrayList<>());
    private static final int MAX_LATENCIES = 1000;

    private final AtomicLong reactTotalSteps = new AtomicLong(0);
    private final AtomicLong reactTotalCalls = new AtomicLong(0);

    private final LongAdder inputBlocked = new LongAdder();
    private final LongAdder outputFiltered = new LongAdder();

    private final ConcurrentHashMap<String, LongAdder> providerCounters = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        requestCounter = Counter.builder("agent_requests_total")
                .description("Total agent requests")
                .tag("application", "agent-module")
                .register(meterRegistry);

        blockedCounter = Counter.builder("agent_requests_blocked_total")
                .description("Total requests blocked by guardrails")
                .tag("application", "agent-module")
                .register(meterRegistry);

        outputFilteredCounter = Counter.builder("agent_guardrails_output_filtered_total")
                .description("Total output filtered by guardrails")
                .tag("application", "agent-module")
                .register(meterRegistry);

        reactStepsCounter = Counter.builder("agent_react_steps_total")
                .description("Total ReAct reasoning steps")
                .tag("application", "agent-module")
                .register(meterRegistry);

        reactCallsCounter = Counter.builder("agent_react_calls_total")
                .description("Total ReAct calls")
                .tag("application", "agent-module")
                .register(meterRegistry);

        requestTimer = Timer.builder("agent_request_latency")
                .description("Agent request latency")
                .tag("application", "agent-module")
                .publishPercentileHistogram()
                .register(meterRegistry);

        latencySummary = DistributionSummary.builder("agent_latency_ms")
                .description("Agent request latency in milliseconds")
                .tag("application", "agent-module")
                .baseUnit("milliseconds")
                .register(meterRegistry);

        // ---- 阶段监控指标 ----
        stageTimer = Timer.builder("agent_stage_duration")
                .description("Duration of each processing stage")
                .tag("application", "agent-module")
                .publishPercentileHistogram()
                .register(meterRegistry);

        stageSuccessCounter = Counter.builder("agent_stage_success_total")
                .description("Successful stage executions")
                .tag("application", "agent-module")
                .register(meterRegistry);

        stageFailCounter = Counter.builder("agent_stage_fail_total")
                .description("Failed stage executions")
                .tag("application", "agent-module")
                .register(meterRegistry);

        llmCallTimer = Timer.builder("agent_llm_call_duration")
                .description("Duration of LLM API calls")
                .tag("application", "agent-module")
                .publishPercentileHistogram()
                .register(meterRegistry);

        llmCallTotalCounter = Counter.builder("agent_llm_call_total")
                .description("Total LLM API calls")
                .tag("application", "agent-module")
                .register(meterRegistry);

        llmCallSuccessCounter = Counter.builder("agent_llm_call_success_total")
                .description("Successful LLM API calls")
                .tag("application", "agent-module")
                .register(meterRegistry);

        llmCallFailCounter = Counter.builder("agent_llm_call_fail_total")
                .description("Failed LLM API calls")
                .tag("application", "agent-module")
                .register(meterRegistry);
    }

    /**
     * 记录一次请求完成。
     *
     * @param endpoint   接口标识，如 "chat", "stream", "react"
     * @param provider   模型标识，如 "zhipu", "qwen"
     * @param latencyMs  耗时（毫秒）
     * @param success    是否成功
     * @param blocked    是否被 Guardrails 拦截
     */
    public void record(String endpoint, String provider, long latencyMs, boolean success, boolean blocked) {
        totalRequests.incrementAndGet();
        endpointCounters.computeIfAbsent(endpoint, k -> new LongAdder()).increment();

        if (blocked) {
            blockedRequests.incrementAndGet();
            inputBlocked.increment();
            blockedCounter.increment();
        } else if (success) {
            successRequests.incrementAndGet();
        } else {
            failedRequests.incrementAndGet();
            endpointErrors.computeIfAbsent(endpoint, k -> new LongAdder()).increment();
        }

        if (provider != null && !provider.isEmpty()) {
            providerCounters.computeIfAbsent(provider, k -> new LongAdder()).increment();
        }

        if (latencyMs > 0) {
            synchronized (latencies) {
                latencies.add(latencyMs);
                if (latencies.size() > MAX_LATENCIES) {
                    latencies.remove(0);
                }
            }
            requestCounter.increment();
            requestTimer.record(Duration.ofMillis(latencyMs));
            latencySummary.record(latencyMs);
        }
    }

    /**
     * 记录某个处理阶段的耗时与结果。
     *
     * @param stage    阶段名称，如 "guardrails_input", "llm_call",
     *                 "guardrails_output", "prompt_build", "react_planning"
     * @param duration 耗时（毫秒）
     * @param success  该阶段是否成功
     */
    public void recordStage(String stage, long duration, boolean success) {
        stageTimer.record(Duration.ofMillis(duration));
        // Micrometer 不支持动态 tag，需要手动 Sample
        meterRegistry.timer("agent_stage_duration",
                        "application", "agent-module",
                        "stage", stage)
                .record(Duration.ofMillis(duration));
        if (success) {
            stageSuccessCounter.increment();
            meterRegistry.counter("agent_stage_success_total",
                            "application", "agent-module",
                            "stage", stage)
                    .increment();
        } else {
            stageFailCounter.increment();
            meterRegistry.counter("agent_stage_fail_total",
                            "application", "agent-module",
                            "stage", stage)
                    .increment();
        }
    }

    /**
     * 记录 LLM API 调用耗时与结果。
     *
     * @param provider  模型提供商，如 "zhipu", "qwen"
     * @param endpoint  调用来源接口，如 "chat", "react", "stream"
     * @param duration  耗时（毫秒）
     * @param success   是否成功
     */
    public void recordLlmCall(String provider, String endpoint, long duration, boolean success) {
        llmCallTotalCounter.increment();
        meterRegistry.counter("agent_llm_call_total",
                        "application", "agent-module",
                        "provider", provider,
                        "endpoint", endpoint)
                .increment();

        llmCallTimer.record(Duration.ofMillis(duration));
        meterRegistry.timer("agent_llm_call_duration",
                        "application", "agent-module",
                        "provider", provider,
                        "endpoint", endpoint)
                .record(Duration.ofMillis(duration));

        if (success) {
            llmCallSuccessCounter.increment();
            meterRegistry.counter("agent_llm_call_success_total",
                            "application", "agent-module",
                            "provider", provider,
                            "endpoint", endpoint)
                    .increment();
        } else {
            llmCallFailCounter.increment();
            meterRegistry.counter("agent_llm_call_fail_total",
                            "application", "agent-module",
                            "provider", provider,
                            "endpoint", endpoint)
                    .increment();
        }
    }

    /**
     * 记录 ReAct 推理步数。
     */
    public void recordReactSteps(int steps) {
        reactTotalSteps.addAndGet(steps);
        reactTotalCalls.incrementAndGet();
        reactStepsCounter.increment(steps);
        reactCallsCounter.increment();
    }

    /**
     * 记录输出过滤次数。
     */
    public void recordOutputFiltered() {
        outputFiltered.increment();
        outputFilteredCounter.increment();
    }

    // ---- 查询方法（供 MonitorController / 前端页面使用） ----

    public long getTotalRequests() {
        return totalRequests.get();
    }

    public long getSuccessRequests() {
        return successRequests.get();
    }

    public long getFailedRequests() {
        return failedRequests.get();
    }

    public long getBlockedRequests() {
        return blockedRequests.get();
    }

    public ConcurrentHashMap<String, Long> getEndpointCounters() {
        ConcurrentHashMap<String, Long> result = new ConcurrentHashMap<>();
        endpointCounters.forEach((k, v) -> result.put(k, v.sum()));
        return result;
    }

    public ConcurrentHashMap<String, Long> getEndpointErrors() {
        ConcurrentHashMap<String, Long> result = new ConcurrentHashMap<>();
        endpointErrors.forEach((k, v) -> result.put(k, v.sum()));
        return result;
    }

    public LatencyStats getLatencyStats() {
        List<Long> snapshot;
        synchronized (latencies) {
            snapshot = new ArrayList<>(latencies);
        }
        if (snapshot.isEmpty()) {
            return new LatencyStats(0, 0, 0, 0, 0);
        }
        Collections.sort(snapshot);
        int size = snapshot.size();
        long sum = snapshot.stream().mapToLong(Long::longValue).sum();
        long p50 = snapshot.get(size * 50 / 100);
        long p95 = snapshot.get(size * 95 / 100);
        long p99 = snapshot.get(size * 99 / 100);
        return new LatencyStats(sum / size, p50, p95, p99, size);
    }

    public double getAvgReactSteps() {
        long calls = reactTotalCalls.get();
        return calls == 0 ? 0 : (double) reactTotalSteps.get() / calls;
    }

    public long getInputBlocked() {
        return inputBlocked.sum();
    }

    public long getOutputFiltered() {
        return outputFiltered.sum();
    }

    public ConcurrentHashMap<String, Long> getProviderCounters() {
        ConcurrentHashMap<String, Long> result = new ConcurrentHashMap<>();
        providerCounters.forEach((k, v) -> result.put(k, v.sum()));
        return result;
    }

    public static class LatencyStats {
        public final long avg;
        public final long p50;
        public final long p95;
        public final long p99;
        public final long count;

        public LatencyStats(long avg, long p50, long p95, long p99, long count) {
            this.avg = avg;
            this.p50 = p50;
            this.p95 = p95;
            this.p99 = p99;
            this.count = count;
        }
    }
}
