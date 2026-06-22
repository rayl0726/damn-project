package meet.coupon.service;

import meet.coupon.config.RedissonConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CouponInventoryServiceTest {

    @Mock
    private RedissonClient redissonClient;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private RedissonConfig.StockLuaScripts stockLuaScripts;
    @Mock
    private CouponTemplateService templateService;
    @Mock
    private ValueOperations<String, String> valueOps;

    @InjectMocks
    private CouponInventoryService inventoryService;

    @Test
    void testDeductStockSuccess() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(stockLuaScripts.deductStock(anyString(), anyString(), eq(1))).thenReturn(99L);

        Integer remain = inventoryService.deductStock(1L, 1, "req-1");

        assertNotNull(remain);
        assertEquals(99, remain);
        verify(valueOps).set(eq("coupon_claim_slot:req-1"), anyString(), eq(7L), any());
    }

    @Test
    void testDeductStockExhausted() {
        when(stockLuaScripts.deductStock(anyString(), anyString(), eq(1))).thenReturn(null);

        Integer remain = inventoryService.deductStock(1L, 1, "req-2");

        assertNull(remain);
    }

    @Test
    void testRollbackStockWithSlotInfo() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("coupon_claim_slot:req-1")).thenReturn("1:5");
        when(stockLuaScripts.rollbackStock(anyString(), anyString(), eq(1), eq("req-1"))).thenReturn(1L);

        boolean result = inventoryService.rollbackStock(1L, 1, "req-1");

        assertTrue(result);
    }

    @Test
    void testRollbackStockFallback() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("coupon_claim_slot:req-1")).thenReturn(null);
        when(stockLuaScripts.rollbackStock(anyString(), anyString(), eq(1), eq("req-1"))).thenReturn(1L);

        boolean result = inventoryService.rollbackStock(1L, 1, "req-1");

        assertTrue(result);
    }
}
