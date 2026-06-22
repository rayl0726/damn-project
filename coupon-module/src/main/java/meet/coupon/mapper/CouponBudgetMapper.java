package meet.coupon.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import meet.coupon.entity.CouponBudget;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDate;

@Mapper
public interface CouponBudgetMapper extends BaseMapper<CouponBudget> {

    @Update("UPDATE coupon_budget SET used_budget = used_budget + #{amount}, daily_used = daily_used + #{amount}, " +
            "status = CASE WHEN total_budget - used_budget - #{amount} <= 0 THEN 0 ELSE status END, " +
            "update_time = NOW(3) " +
            "WHERE dimension_type = #{dimensionType} AND dimension_id = #{dimensionId} " +
            "AND total_budget - used_budget >= #{amount} AND status = 1")
    int deductBudget(@Param("dimensionType") int dimensionType, @Param("dimensionId") Long dimensionId,
                     @Param("amount") BigDecimal amount);

    @Update("UPDATE coupon_budget SET daily_used = 0, budget_date = #{today}, update_time = NOW(3) " +
            "WHERE dimension_type = 3 AND budget_date < #{today}")
    int resetDailyBudget(@Param("today") LocalDate today);
}
