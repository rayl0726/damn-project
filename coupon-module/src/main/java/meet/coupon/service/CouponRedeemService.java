package meet.coupon.service;

import meet.coupon.entity.CouponInstance;
import meet.coupon.entity.CouponTemplate;
import meet.coupon.enums.CouponInstanceStatus;
import meet.coupon.mapper.CouponInstanceMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class CouponRedeemService {

    private static final Logger log = LoggerFactory.getLogger(CouponRedeemService.class);

    private final CouponInstanceMapper instanceMapper;
    private final CouponTemplateService templateService;
    private final StackRuleService stackRuleService;

    public CouponRedeemService(CouponInstanceMapper instanceMapper,
                                CouponTemplateService templateService,
                                StackRuleService stackRuleService) {
        this.instanceMapper = instanceMapper;
        this.templateService = templateService;
        this.stackRuleService = stackRuleService;
    }

    /**
     * 核销校验：检查单张券是否可用于当前订单
     */
    public boolean validate(Long userId, Long instanceId, BigDecimal orderAmount, List<Long> itemIds) {
        String tableName = getTableName(userId);
        CouponInstance instance = instanceMapper.selectById(instanceId);
        if (instance == null || !instance.getUserId().equals(userId)) {
            return false;
        }
        if (instance.getStatus() != CouponInstanceStatus.UNUSED.getCode()) {
            return false;
        }
        if (instance.getExpireTime() != null && instance.getExpireTime().isBefore(LocalDateTime.now())) {
            return false;
        }

        CouponTemplate template = templateService.getTemplateById(instance.getTemplateId());
        if (template == null || template.getStatus() != meet.coupon.enums.TemplateStatus.ACTIVE.getCode()) {
            return false;
        }
        if (template.getThreshold() != null && orderAmount.compareTo(template.getThreshold()) < 0) {
            return false;
        }
        // TODO: 适用商品范围校验（itemIds）
        return true;
    }

    /**
     * 计算最优券组合：给定订单金额 + 用户券列表，返回减免金额最大的组合
     */
    public List<CouponInstance> calculateOptimalCombination(Long userId, BigDecimal orderAmount) {
        // 1. 查询用户所有未使用且未过期的券
        String tableName = getTableName(userId);
        List<CouponInstance> available = instanceMapper.selectByUser(tableName, userId, CouponInstanceStatus.UNUSED.getCode());
        available = available.stream()
                .filter(i -> i.getExpireTime() == null || i.getExpireTime().isAfter(LocalDateTime.now()))
                .collect(Collectors.toList());

        if (available.isEmpty()) {
            return Collections.emptyList();
        }

        // 2. 加载模板信息
        Map<Long, CouponTemplate> templateMap = new HashMap<>();
        for (CouponInstance instance : available) {
            CouponTemplate template = templateService.getTemplateById(instance.getTemplateId());
            if (template != null) {
                templateMap.put(instance.getTemplateId(), template);
            }
        }

        // 3. 过滤不满足门槛的券
        List<CouponInstance> qualified = available.stream()
                .filter(i -> {
                    CouponTemplate t = templateMap.get(i.getTemplateId());
                    return t == null || t.getThreshold() == null || orderAmount.compareTo(t.getThreshold()) >= 0;
                })
                .collect(Collectors.toList());

        // 4. 按 type 分组
        Map<Integer, List<CouponInstance>> typeGroup = new HashMap<>();
        for (CouponInstance instance : qualified) {
            CouponTemplate t = templateMap.get(instance.getTemplateId());
            int type = t != null ? t.getCouponType() : 0;
            typeGroup.computeIfAbsent(type, k -> new ArrayList<>()).add(instance);
        }

        // 5. 每组内按面额降序排序
        for (List<CouponInstance> list : typeGroup.values()) {
            list.sort((a, b) -> {
                BigDecimal amountA = getAmount(templateMap.get(a.getTemplateId()));
                BigDecimal amountB = getAmount(templateMap.get(b.getTemplateId()));
                return amountB.compareTo(amountA);
            });
        }

        // 6. 回溯法寻找最优组合
        List<CouponInstance> bestCombination = new ArrayList<>();
        BigDecimal[] bestDiscount = {BigDecimal.ZERO};

        List<Integer> types = new ArrayList<>(typeGroup.keySet());
        backtrack(types, 0, typeGroup, templateMap, new ArrayList<>(), BigDecimal.ZERO, bestCombination, bestDiscount, orderAmount);

        log.info("Optimal combination calculated: userId={}, orderAmount={}, discount={}, count={}",
                userId, orderAmount, bestDiscount[0], bestCombination.size());
        return bestCombination;
    }

    private void backtrack(List<Integer> types, int index,
                           Map<Integer, List<CouponInstance>> typeGroup,
                           Map<Long, CouponTemplate> templateMap,
                           List<CouponInstance> current,
                           BigDecimal currentDiscount,
                           List<CouponInstance> bestCombination,
                           BigDecimal[] bestDiscount,
                           BigDecimal orderAmount) {
        if (index == types.size()) {
            if (currentDiscount.compareTo(bestDiscount[0]) > 0) {
                bestDiscount[0] = currentDiscount;
                bestCombination.clear();
                bestCombination.addAll(new ArrayList<>(current));
            }
            return;
        }

        int type = types.get(index);
        List<CouponInstance> instances = typeGroup.get(type);

        // 选择0张该 type 的券
        backtrack(types, index + 1, typeGroup, templateMap, current, currentDiscount, bestCombination, bestDiscount, orderAmount);

        // 选择1张该 type 的最优券（互斥规则：同一 type 默认只能选一张）
        for (CouponInstance instance : instances) {
            // 校验是否与已选券叠加
            boolean canStack = true;
            for (CouponInstance selected : current) {
                CouponTemplate t1 = templateMap.get(instance.getTemplateId());
                CouponTemplate t2 = templateMap.get(selected.getTemplateId());
                if (t1 != null && t2 != null && !stackRuleService.canStack(t1.getCouponType(), t2.getCouponType())) {
                    canStack = false;
                    break;
                }
            }
            if (!canStack) continue;

            BigDecimal discount = getAmount(templateMap.get(instance.getTemplateId()));
            // 校验总折扣不超过订单金额
            if (currentDiscount.add(discount).compareTo(orderAmount) > 0) {
                continue;
            }

            current.add(instance);
            backtrack(types, index + 1, typeGroup, templateMap, current,
                    currentDiscount.add(discount), bestCombination, bestDiscount, orderAmount);
            current.remove(current.size() - 1);
            break; // 同一 type 只选最优的一张（互斥）
        }
    }

    private BigDecimal getAmount(CouponTemplate template) {
        return template != null && template.getAmount() != null ? template.getAmount() : BigDecimal.ZERO;
    }

    private String getTableName(Long userId) {
        int shard = (int) (userId % 256);
        return String.format("coupon_instance_%02d", shard);
    }
}
