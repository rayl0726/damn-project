package meet.coupon.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@TableName("coupon_budget")
public class CouponBudget {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("dimension_type")
    private Integer dimensionType;

    @TableField("dimension_id")
    private Long dimensionId;

    @TableField("total_budget")
    private BigDecimal totalBudget;

    @TableField("used_budget")
    private BigDecimal usedBudget;

    @TableField("daily_budget")
    private BigDecimal dailyBudget;

    @TableField("daily_used")
    private BigDecimal dailyUsed;

    @TableField("budget_date")
    private LocalDate budgetDate;

    private Integer status;

    @TableField("create_time")
    private LocalDateTime createTime;

    @TableField("update_time")
    private LocalDateTime updateTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Integer getDimensionType() { return dimensionType; }
    public void setDimensionType(Integer dimensionType) { this.dimensionType = dimensionType; }

    public Long getDimensionId() { return dimensionId; }
    public void setDimensionId(Long dimensionId) { this.dimensionId = dimensionId; }

    public BigDecimal getTotalBudget() { return totalBudget; }
    public void setTotalBudget(BigDecimal totalBudget) { this.totalBudget = totalBudget; }

    public BigDecimal getUsedBudget() { return usedBudget; }
    public void setUsedBudget(BigDecimal usedBudget) { this.usedBudget = usedBudget; }

    public BigDecimal getDailyBudget() { return dailyBudget; }
    public void setDailyBudget(BigDecimal dailyBudget) { this.dailyBudget = dailyBudget; }

    public BigDecimal getDailyUsed() { return dailyUsed; }
    public void setDailyUsed(BigDecimal dailyUsed) { this.dailyUsed = dailyUsed; }

    public LocalDate getBudgetDate() { return budgetDate; }
    public void setBudgetDate(LocalDate budgetDate) { this.budgetDate = budgetDate; }

    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }

    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }

    public LocalDateTime getUpdateTime() { return updateTime; }
    public void setUpdateTime(LocalDateTime updateTime) { this.updateTime = updateTime; }
}
