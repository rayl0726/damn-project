package meet.coupon.config;

import org.redisson.api.RedissonClient;
import org.redisson.api.RScript;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Collections;

@Configuration
public class RedissonConfig {

    /**
     * 分段库存扣减 Lua 脚本
     * KEYS[1] = stock key (e.g. coupon_stock:{templateId}:{slot})
     * ARGV[1] = amount to deduct (default 1)
     * 返回: 剩余库存 (>=0 成功, -1 库存不足, -2 库存已耗尽)
     */
    public static final String STOCK_DEDUCT_LUA =
            "local stock = redis.call('get', KEYS[1]); " +
            "if stock == false then return -2; end; " +
            "local s = tonumber(stock); " +
            "if s <= 0 then return -1; end; " +
            "local deduct = tonumber(ARGV[1]); " +
            "local remain = s - deduct; " +
            "if remain < 0 then return -1; end; " +
            "redis.call('set', KEYS[1], remain); " +
            "redis.call('hincrby', 'coupon_stock_total:' .. KEYS[2], KEYS[1], -deduct); " +
            "return remain;";

    /**
     * 分段库存回滚 Lua 脚本
     * KEYS[1] = stock key
     * ARGV[1] = amount to rollback
     * ARGV[2] = rollback requestId (幂等)
     * 返回: 1=成功, 0=已回滚(幂等), -1=异常
     */
    public static final String STOCK_ROLLBACK_LUA =
            "local rollbackKey = 'coupon_stock_rollback:' .. ARGV[2]; " +
            "if redis.call('exists', rollbackKey) == 1 then return 0; end; " +
            "local stock = redis.call('get', KEYS[1]); " +
            "if stock == false then return -1; end; " +
            "local amount = tonumber(ARGV[1]); " +
            "redis.call('incrby', KEYS[1], amount); " +
            "redis.call('hincrby', 'coupon_stock_total:' .. KEYS[2], KEYS[1], amount); " +
            "redis.call('set', rollbackKey, '1', 'EX', 86400); " +
            "return 1;";

    @Bean
    public StockLuaScripts stockLuaScripts(RedissonClient redissonClient) {
        return new StockLuaScripts(redissonClient);
    }

    public static class StockLuaScripts {
        private final RedissonClient redissonClient;

        public StockLuaScripts(RedissonClient redissonClient) {
            this.redissonClient = redissonClient;
        }

        public Long deductStock(String stockKey, String templateId, int amount) {
            String totalKey = "coupon_stock_total:" + templateId;
            return (Long) redissonClient.getScript().eval(
                    RScript.Mode.READ_WRITE,
                    STOCK_DEDUCT_LUA,
                    RScript.ReturnType.INTEGER,
                    java.util.Arrays.asList(stockKey, totalKey),
                    String.valueOf(amount)
            );
        }

        public Long rollbackStock(String stockKey, String templateId, int amount, String requestId) {
            String totalKey = "coupon_stock_total:" + templateId;
            return (Long) redissonClient.getScript().eval(
                    RScript.Mode.READ_WRITE,
                    STOCK_ROLLBACK_LUA,
                    RScript.ReturnType.INTEGER,
                    java.util.Arrays.asList(stockKey, totalKey),
                    String.valueOf(amount),
                    requestId
            );
        }
    }
}
