package meet.coupon.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import meet.coupon.entity.CouponBudget;
import meet.coupon.mapper.CouponBudgetMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

@Service
public class BudgetService extends ServiceImpl<CouponBudgetMapper, CouponBudget> {

    private static final Logger log = LoggerFactory.getLogger(BudgetService.class);

    public enum DimensionType {
        ACTIVITY(1), TEMPLATE(2), DAILY(3);
        final int code;
        DimensionType(int code) { this.code = code; }
    }

    /**
     * 扣减预算
     * @return true=成功, false=预算不足或已熔断
     */
    @Transactional
    public boolean deductBudget(DimensionType type, Long dimensionId, BigDecimal amount) {
        int updated = baseMapper.deductBudget(type.code, dimensionId, amount);
        if (updated == 0) {
            log.warn("Budget insufficient or exhausted: type={}, id={}", type, dimensionId);
            return false;
        }
        return true;
    }

    /**
     * 每日预算重置
     */
    @Transactional
    public void resetDailyBudget() {
        baseMapper.resetDailyBudget(LocalDate.now());
        log.info("Daily budget reset completed");
    }

    /**
     * 预算熔断检查
     */
    public boolean isFuseActive(DimensionType type, Long dimensionId) {
        CouponBudget budget = lambdaQuery()
                .eq(CouponBudget::getDimensionType, type.code)
                .eq(CouponBudget::getDimensionId, dimensionId)
                .one();
        return budget != null && budget.getStatus() == 0;
    }

    /**
     * 查询预算列表
     */
    public java.util.List<CouponBudget> listBudgets(Long dimensionId, Integer dimensionType) {
        return lambdaQuery()
                .eq(dimensionId != null, CouponBudget::getDimensionId, dimensionId)
                .eq(dimensionType != null, CouponBudget::getDimensionType, dimensionType)
                .list();
    }
}
