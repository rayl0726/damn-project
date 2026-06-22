package meet.coupon.controller;

import meet.coupon.dto.BatchClaimRequest;
import meet.coupon.entity.CouponInstance;
import meet.coupon.service.BatchClaimService;
import meet.coupon.service.CouponClaimService;
import meet.coupon.service.CouponInstanceService;
import meet.coupon.service.CouponInventoryService;
import meet.coupon.service.CouponRedeemService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/coupon")
public class CouponController {

    private final CouponClaimService claimService;
    private final CouponInstanceService instanceService;
    private final CouponInventoryService inventoryService;
    private final CouponRedeemService redeemService;
    private final BatchClaimService batchClaimService;

    public CouponController(CouponClaimService claimService,
                             CouponInstanceService instanceService,
                             CouponInventoryService inventoryService,
                             CouponRedeemService redeemService,
                             BatchClaimService batchClaimService) {
        this.claimService = claimService;
        this.instanceService = instanceService;
        this.inventoryService = inventoryService;
        this.redeemService = redeemService;
        this.batchClaimService = batchClaimService;
    }

    /**
     * 领券
     */
    @PostMapping("/claim")
    public ResponseEntity<String> claim(
            @RequestParam Long userId,
            @RequestParam Long templateId,
            @RequestParam(required = false) Long activityId) {
        String requestId = claimService.claim(userId, templateId, activityId);
        return ResponseEntity.ok(requestId);
    }

    /**
     * 我的券列表
     */
    @GetMapping("/my")
    public ResponseEntity<List<CouponInstance>> myCoupons(
            @RequestParam Long userId,
            @RequestParam(required = false) Integer status) {
        return ResponseEntity.ok(instanceService.listByUser(userId, status));
    }

    /**
     * 下单冻结券
     */
    @PostMapping("/freeze")
    public ResponseEntity<Boolean> freeze(
            @RequestParam Long userId,
            @RequestParam Long instanceId,
            @RequestParam Long orderId) {
        return ResponseEntity.ok(instanceService.freeze(userId, instanceId, orderId));
    }

    /**
     * 支付核销券
     */
    @PostMapping("/redeem")
    public ResponseEntity<Boolean> redeem(
            @RequestParam Long userId,
            @RequestParam Long instanceId,
            @RequestParam Long orderId) {
        return ResponseEntity.ok(instanceService.redeem(userId, instanceId, orderId));
    }

    /**
     * 整单退券
     */
    @PostMapping("/refund")
    public ResponseEntity<Boolean> refund(@RequestParam Long orderId) {
        return ResponseEntity.ok(instanceService.refundByOrder(orderId));
    }

    /**
     * 核销校验
     */
    @GetMapping("/validate")
    public ResponseEntity<Boolean> validate(
            @RequestParam Long userId,
            @RequestParam Long instanceId,
            @RequestParam BigDecimal orderAmount) {
        return ResponseEntity.ok(redeemService.validate(userId, instanceId, orderAmount, null));
    }

    /**
     * 最优券组合计算
     */
    @GetMapping("/optimal")
    public ResponseEntity<List<CouponInstance>> optimal(
            @RequestParam Long userId,
            @RequestParam BigDecimal orderAmount) {
        return ResponseEntity.ok(redeemService.calculateOptimalCombination(userId, orderAmount));
    }

    /**
     * 批量发券
     */
    @PostMapping("/batch-claim")
    public ResponseEntity<String> batchClaim(@RequestBody BatchClaimRequest request) {
        batchClaimService.batchClaim(request);
        return ResponseEntity.ok("Batch claim submitted, count=" + request.getUserIds().size());
    }

    /**
     * 查询模板实时库存
     */
    @GetMapping("/stock/{templateId}")
    public ResponseEntity<Integer> getStock(@PathVariable Long templateId) {
        return ResponseEntity.ok(inventoryService.getRemainingStock(templateId));
    }
}
