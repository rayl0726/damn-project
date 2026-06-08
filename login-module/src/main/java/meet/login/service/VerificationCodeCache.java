package meet.login.service;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class VerificationCodeCache {

    private static final int CODE_LENGTH = 6;
    private static final int CODE_TTL_MINUTES = 5;
    private static final int SEND_INTERVAL_SECONDS = 60;

    private final ConcurrentHashMap<String, CodeEntry> cache = new ConcurrentHashMap<>();

    static class CodeEntry {
        final String code;
        final Instant sentAt;
        final Instant expiresAt;

        CodeEntry(String code, Instant sentAt) {
            this.code = code;
            this.sentAt = sentAt;
            this.expiresAt = sentAt.plus(CODE_TTL_MINUTES, ChronoUnit.MINUTES);
        }
    }

    public String generate(String phone) {
        CodeEntry existing = cache.get(phone);
        if (existing != null && ChronoUnit.SECONDS.between(existing.sentAt, Instant.now()) < SEND_INTERVAL_SECONDS) {
            throw new IllegalArgumentException("验证码已发送，请60秒后重试");
        }
        String code = randomCode();
        cache.put(phone, new CodeEntry(code, Instant.now()));
        System.out.println("[SMS模拟] 向 " + phone + " 发送验证码: " + code);
        return code;
    }

    public void verify(String phone, String code) {
        CodeEntry entry = cache.get(phone);
        if (entry == null || Instant.now().isAfter(entry.expiresAt)) {
            throw new IllegalArgumentException("验证码已过期，请重新获取");
        }
        if (!entry.code.equals(code)) {
            throw new IllegalArgumentException("验证码错误");
        }
    }

    public void remove(String phone) {
        cache.remove(phone);
    }

    private String randomCode() {
        int code = ThreadLocalRandom.current().nextInt(100000, 999999);
        return String.valueOf(code);
    }
}