package meet.coupon.controller;

import meet.coupon.entity.CouponBudget;
import meet.coupon.entity.CouponTemplate;
import meet.coupon.service.BudgetService;
import meet.coupon.service.CouponInventoryService;
import meet.coupon.service.CouponTemplateService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/coupon/dashboard")
public class DashboardController {

    private final CouponTemplateService templateService;
    private final CouponInventoryService inventoryService;
    private final BudgetService budgetService;

    public DashboardController(CouponTemplateService templateService,
                                CouponInventoryService inventoryService,
                                BudgetService budgetService) {
        this.templateService = templateService;
        this.inventoryService = inventoryService;
        this.budgetService = budgetService;
    }

    /**
     * 券效果看板：发券量/领取率/核销量/库存余量
     */
    @GetMapping("/overview")
    public ResponseEntity<Map<String, Object>> overview(@RequestParam Long templateId) {
        Map<String, Object> result = new HashMap<>();

        CouponTemplate template = templateService.getById(templateId);
        if (template == null) {
            return ResponseEntity.ok(result);
        }

        int remainingStock = inventoryService.getRemainingStock(templateId);
        int totalStock = template.getTotalStock() != null ? template.getTotalStock() : 0;
        int claimed = totalStock - remainingStock;

        result.put("templateId", templateId);
        result.put("templateName", template.getName());
        result.put("totalStock", totalStock);
        result.put("remainingStock", remainingStock);
        result.put("claimedCount", claimed);
        result.put("claimRate", totalStock > 0
                ? BigDecimal.valueOf(claimed).divide(BigDecimal.valueOf(totalStock), 4, java.math.RoundingMode.HALF_UP)
                : BigDecimal.ZERO);
        result.put("status", template.getStatus());

        return ResponseEntity.ok(result);
    }

    /**
     * 批量模板概览
     */
    @GetMapping("/templates")
    public ResponseEntity<List<CouponTemplate>> listTemplates() {
        return ResponseEntity.ok(templateService.list());
    }

    /**
     * 预算看板
     */
    @GetMapping("/budget")
    public ResponseEntity<List<CouponBudget>> budget(
            @RequestParam(required = false) Long dimensionId,
            @RequestParam(required = false) Integer dimensionType) {
        return ResponseEntity.ok(budgetService.listBudgets(dimensionId, dimensionType));
    }
}
