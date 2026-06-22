package meet.coupon.job;

import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import meet.coupon.mapper.CouponInstanceMapper;
import meet.coupon.service.BudgetService;
import meet.coupon.service.CouponInstanceService;
import meet.coupon.service.CouponInventoryService;
import meet.coupon.service.CouponTemplateService;
import meet.coupon.service.ReconciliationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class CouponJob {

    private static final Logger log = LoggerFactory.getLogger(CouponJob.class);
    private static final int SHARD_COUNT = 256;

    private final CouponInstanceService instanceService;
    private final BudgetService budgetService;
    private final CouponTemplateService templateService;
    private final ReconciliationService reconciliationService;
    private final CouponInstanceMapper instanceMapper;
    private final CouponInventoryService inventoryService;

    public CouponJob(CouponInstanceService instanceService,
                      BudgetService budgetService,
                      CouponTemplateService templateService,
                      ReconciliationService reconciliationService,
                      CouponInstanceMapper instanceMapper,
                      CouponInventoryService inventoryService) {
        this.instanceService = instanceService;
        this.budgetService = budgetService;
        this.templateService = templateService;
        this.reconciliationService = reconciliationService;
        this.instanceMapper = instanceMapper;
        this.inventoryService = inventoryService;
    }

    /**
     * 过期券扫描 - 每日凌晨2点，分片广播并行处理 256 张分表
     */
    @XxlJob("expireCouponScanJob")
    public void expireCouponScan() {
        int shardIndex = XxlJobHelper.getShardIndex();
        int shardTotal = XxlJobHelper.getShardTotal();
        if (shardTotal <= 0) shardTotal = 1;

        XxlJobHelper.log("Starting expire coupon scan, shardIndex=" + shardIndex + ", shardTotal=" + shardTotal);
        LocalDateTime now = LocalDateTime.now();
        int totalUpdated = 0;

        for (int i = shardIndex; i < SHARD_COUNT; i += shardTotal) {
            String tableName = String.format("coupon_instance_%02x", i);
            int updated = 0;
            int batchCount;
            do {
                batchCount = instanceMapper.expireScan(tableName, now);
                updated += batchCount;
            } while (batchCount >= 1000);
            totalUpdated += updated;
            if (updated > 0) {
                XxlJobHelper.log("Expired " + updated + " coupons in table " + tableName);
            }
        }

        XxlJobHelper.log("Expire coupon scan completed, totalUpdated=" + totalUpdated);
    }

    /**
     * 库存预热 - 手动触发，参数为逗号分隔的 templateId 列表
     */
    @XxlJob("preloadStockJob")
    public void preloadStock() {
        String param = XxlJobHelper.getJobParam();
        XxlJobHelper.log("Preloading stock for templates: " + param);
        if (param == null || param.isEmpty()) {
            XxlJobHelper.log("No template IDs provided, skipping preload");
            return;
        }

        String[] ids = param.split(",");
        for (String idStr : ids) {
            try {
                Long templateId = Long.valueOf(idStr.trim());
                inventoryService.initStock(templateId);
                XxlJobHelper.log("Preloaded stock for template " + templateId);
            } catch (Exception e) {
                XxlJobHelper.log("Failed to preload stock for template " + idStr + ": " + e.getMessage());
            }
        }
        XxlJobHelper.log("Stock preload completed");
    }

    /**
     * T+7 归档迁移 - 每日凌晨3点
     */
    @XxlJob("archiveMigrationJob")
    public void archiveMigration() {
        XxlJobHelper.log("Starting archive migration...");
        // TODO: 实现归档迁移逻辑（迁移到 TiDB）
        XxlJobHelper.log("Archive migration completed");
    }

    /**
     * 三方对账 - 每小时
     */
    @XxlJob("reconciliationJob")
    public void reconciliation() {
        XxlJobHelper.log("Starting reconciliation...");
        try {
            reconciliationService.reconcile();
            XxlJobHelper.log("Reconciliation completed successfully");
        } catch (Exception e) {
            XxlJobHelper.log("Reconciliation failed: " + e.getMessage());
            throw new RuntimeException("Reconciliation failed", e);
        }
    }

    /**
     * 预算日重置 - 每日0点
     */
    @XxlJob("budgetResetJob")
    public void budgetReset() {
        XxlJobHelper.log("Starting budget reset...");
        budgetService.resetDailyBudget();
        XxlJobHelper.log("Budget reset completed");
    }
}
