package meet.coupon.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
public class CaptchaService {

    private final StringRedisTemplate redisTemplate;
    private static final String CAPTCHA_PREFIX = "coupon:captcha:";
    private static final long CAPTCHA_TTL_MINUTES = 5;

    public CaptchaService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public String generateCaptcha(Long userId) {
        String code = String.valueOf((int) (Math.random() * 9000) + 1000);
        redisTemplate.opsForValue().set(
                CAPTCHA_PREFIX + userId, code, CAPTCHA_TTL_MINUTES, TimeUnit.MINUTES);
        return code;
    }

    public boolean validate(Long userId, String code) {
        String key = CAPTCHA_PREFIX + userId;
        String cached = redisTemplate.opsForValue().get(key);
        if (cached != null && cached.equals(code)) {
            redisTemplate.delete(key);
            return true;
        }
        return false;
    }

    public boolean isCaptchaRequired(Long userId) {
        return redisTemplate.hasKey(CAPTCHA_PREFIX + userId);
    }
}
