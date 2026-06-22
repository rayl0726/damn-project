package meet.coupon.service;

import meet.coupon.entity.CouponInstance;
import meet.coupon.entity.CouponTemplate;
import meet.coupon.mapper.CouponInstanceMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CouponRedeemServiceTest {

    @Mock
    private CouponTemplateService templateService;
    @Mock
    private CouponInstanceMapper instanceMapper;
    @Mock
    private StackRuleService stackRuleService;
    @InjectMocks
    private CouponRedeemService redeemService;

    @Test
    void testCalculateOptimalCombination() {
        // 准备数据：用户有 3 张券
        CouponInstance inst1 = createInstance(1L, 1L, new BigDecimal("10"), 1); // 满减 10 元
        CouponInstance inst2 = createInstance(2L, 2L, new BigDecimal("5"), 1);  // 满减 5 元
        CouponInstance inst3 = createInstance(3L, 3L, new BigDecimal("20"), 2); // 折扣券 20%

        when(instanceMapper.selectByUser(anyString(), eq(1L), eq(0))).thenReturn(Arrays.asList(inst1, inst2, inst3));

        CouponTemplate t1 = createTemplate(1L, 1, new BigDecimal("10"), new BigDecimal("50"));
        CouponTemplate t2 = createTemplate(2L, 1, new BigDecimal("5"), new BigDecimal("30"));
        CouponTemplate t3 = createTemplate(3L, 2, new BigDecimal("0.8"), new BigDecimal("100"));

        when(templateService.getTemplateById(1L)).thenReturn(t1);
        when(templateService.getTemplateById(2L)).thenReturn(t2);
        when(templateService.getTemplateById(3L)).thenReturn(t3);
        when(stackRuleService.canStack(anyInt(), anyInt())).thenReturn(true);

        // 执行：订单金额 100 元
        List<CouponInstance> result = redeemService.calculateOptimalCombination(1L, new BigDecimal("100"));

        // 验证：最优组合应该包含 type=1 面额最大的 inst1 + type=2 的 inst3
        assertNotNull(result);
        assertEquals(2, result.size());
        assertTrue(result.stream().anyMatch(i -> i.getId().equals(1L)));
        assertTrue(result.stream().anyMatch(i -> i.getId().equals(3L)));
    }

    @Test
    void testValidateWithInsufficientAmount() {
        CouponInstance inst = createInstance(1L, 1L, new BigDecimal("10"), 1);
        CouponTemplate template = createTemplate(1L, 1, new BigDecimal("10"), new BigDecimal("100"));

        when(instanceMapper.selectById(1L)).thenReturn(inst);
        when(templateService.getById(1L)).thenReturn(template);

        boolean valid = redeemService.validate(1L, 1L, new BigDecimal("50"), null);
        assertFalse(valid);
    }

    private CouponInstance createInstance(Long id, Long templateId, BigDecimal amount, int type) {
        CouponInstance inst = new CouponInstance();
        inst.setId(id);
        inst.setUserId(1L);
        inst.setTemplateId(templateId);
        inst.setStatus(0);
        return inst;
    }

    private CouponTemplate createTemplate(Long id, int type, BigDecimal amount, BigDecimal threshold) {
        CouponTemplate t = new CouponTemplate();
        t.setId(id);
        t.setCouponType(type);
        t.setAmount(amount);
        t.setThreshold(threshold);
        return t;
    }
}
