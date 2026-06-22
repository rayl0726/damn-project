package meet.coupon;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class CouponPressureTest {

    private static final String BASE_URL = "http://localhost:8081/api/coupon";
    private static final int CONCURRENCY = 100;
    private static final int TOTAL_REQUESTS = 10000;

    @Test
    public void testClaimPressure() throws InterruptedException {
        RestTemplate restTemplate = new RestTemplate();
        ExecutorService executor = Executors.newFixedThreadPool(CONCURRENCY);
        CountDownLatch latch = new CountDownLatch(TOTAL_REQUESTS);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < TOTAL_REQUESTS; i++) {
            final long userId = i % 1000 + 1;
            final long templateId = 1; // 确保已创建模板
            executor.submit(() -> {
                try {
                    String url = BASE_URL + "/claim?userId=" + userId + "&templateId=" + templateId;
                    String result = restTemplate.postForObject(url, null, String.class);
                    if (result != null && !result.isEmpty()) {
                        successCount.incrementAndGet();
                    } else {
                        failCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    failCount.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        long duration = System.currentTimeMillis() - startTime;

        double qps = TOTAL_REQUESTS * 1000.0 / duration;
        System.out.println("=== Pressure Test Result ===");
        System.out.println("Total: " + TOTAL_REQUESTS);
        System.out.println("Success: " + successCount.get());
        System.out.println("Fail: " + failCount.get());
        System.out.println("Duration(ms): " + duration);
        System.out.println("QPS: " + String.format("%.2f", qps));
        System.out.println("Success Rate: " + String.format("%.2f%%", successCount.get() * 100.0 / TOTAL_REQUESTS));

        executor.shutdown();
    }
}
