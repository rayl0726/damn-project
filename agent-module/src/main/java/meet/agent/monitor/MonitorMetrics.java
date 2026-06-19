package meet.agent.monitor;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * 内存监控指标收集器。
 * <p>
 * 采用无锁数据结构（AtomicLong / LongAdder / ConcurrentHashMap），
 * 保证高并发场景下的性能和线程安全。
 * <p>
 * 当前为内存存储，服务重启后指标清零。如需持久化，可对接 Micrometer + Prometheus。
 */
@Component
public class MonitorMetrics {

    // ---- 总体统计 ----
    private final AtomicLong totalRequests = new AtomicLong(0);
    private final AtomicLong successRequests = new AtomicLong(0);
    private final AtomicLong failedRequests = new AtomicLong(0);
    private final AtomicLong blockedRequests = new AtomicLong(0);

    // ---- 接口维度统计 ----
    private final ConcurrentHashMap<String, LongAdder> endpointCounters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LongAdder> endpointErrors = new ConcurrentHashMap<>();

    // ---- 延迟统计（滑动窗口保留最近 1000 条）----
    private final List<Long> latencies = Collections.synchronizedList(new ArrayList<>());
    private static final int MAX_LATENCIES = 1000;

    // ---- ReAct 统计 ----
    private final AtomicLong reactTotalSteps = new AtomicLong(0);
    private final AtomicLong reactTotalCalls = new AtomicLong(0);

    // ---- Guardrails 统计 ----
    private final LongAdder inputBlocked = new LongAdder();
    private final LongAdder outputFiltered = new LongAdder();

    // ---- 模型调用分布 ----
    private final ConcurrentHashMap<String, LongAdder> providerCounters = new ConcurrentHashMap<>();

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
        }
    }

    /**
     * 记录 ReAct 推理步数。
     */
    public void recordReactSteps(int steps) {
        reactTotalSteps.addAndGet(steps);
        reactTotalCalls.incrementAndGet();
    }

    /**
     * 记录输出过滤次数。
     */
    public void recordOutputFiltered() {
        outputFiltered.increment();
    }

    // ---- 查询方法 ----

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
