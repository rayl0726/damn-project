package meet.coupon.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;

@Component
public class CouponMetrics {

    private final MeterRegistry meterRegistry;
    private final AtomicInteger degradationActive = new AtomicInteger(0);

    public CouponMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;

        Gauge.builder("coupon_degradation_active", degradationActive, AtomicInteger::get)
                .description("Coupon service degradation status")
                .register(meterRegistry);
    }

    public Counter claimCounter(String templateId, String status) {
        return Counter.builder("coupon_claim_total")
                .tag("template_id", templateId)
                .tag("status", status)
                .register(meterRegistry);
    }

    public Timer claimTimer() {
        return Timer.builder("coupon_claim_latency_seconds")
                .description("Coupon claim latency")
                .register(meterRegistry);
    }

    public void setStockRemaining(String templateId, double remaining) {
        Gauge.builder("coupon_stock_remaining", () -> remaining)
                .tag("template_id", templateId)
                .register(meterRegistry);
    }

    public void setBudgetRemaining(String dimensionType, String dimensionId, double remaining) {
        Gauge.builder("coupon_budget_remaining", () -> remaining)
                .tag("dimension_type", dimensionType)
                .tag("dimension_id", dimensionId)
                .register(meterRegistry);
    }

    public void setDegradationActive(boolean active) {
        degradationActive.set(active ? 1 : 0);
    }
}
