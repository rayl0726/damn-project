package meet.coupon.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import meet.coupon.entity.CouponStackRule;
import meet.coupon.mapper.CouponStackRuleMapper;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class StackRuleService extends ServiceImpl<CouponStackRuleMapper, CouponStackRule> {

    /**
     * 判断两个模板是否可以叠加使用
     */
    public boolean canStack(Long templateIdA, Long templateIdB) {
        if (templateIdA.equals(templateIdB)) {
            return false; // 同一模板默认互斥
        }
        CouponStackRule ruleA = baseMapper.selectByTemplateId(templateIdA);
        CouponStackRule ruleB = baseMapper.selectByTemplateId(templateIdB);
        return canStack(ruleA, ruleB);
    }

    /**
     * 判断两个券类型是否可以叠加
     */
    public boolean canStack(Integer typeA, Integer typeB) {
        if (typeA.equals(typeB)) {
            return false;
        }
        List<CouponStackRule> rules = baseMapper.selectByCanStackType(typeA);
        for (CouponStackRule rule : rules) {
            List<Integer> canStackTypes = parseTypes(rule.getCanStackTypes());
            if (canStackTypes.contains(typeB)) {
                return true;
            }
        }
        return false;
    }

    private boolean canStack(CouponStackRule ruleA, CouponStackRule ruleB) {
        if (ruleA == null || ruleB == null) {
            return true; // 无明确规则时默认可叠加
        }
        // 检查 A 的 cannot_stack_ids 是否包含 B
        List<Long> cannotA = parseIds(ruleA.getCannotStackIds());
        if (cannotA.contains(ruleB.getTemplateId())) {
            return false;
        }
        // 检查 B 的 cannot_stack_ids 是否包含 A
        List<Long> cannotB = parseIds(ruleB.getCannotStackIds());
        if (cannotB.contains(ruleA.getTemplateId())) {
            return false;
        }
        // 检查 A 的可叠加类型是否包含 B 的类型（假设需要补充 type 字段，这里简化为默认可叠加）
        return true;
    }

    private List<Integer> parseTypes(String str) {
        if (str == null || str.isEmpty()) {
            return Collections.emptyList();
        }
        return Arrays.stream(str.split(","))
                .map(Integer::parseInt)
                .collect(Collectors.toList());
    }

    private List<Long> parseIds(String str) {
        if (str == null || str.isEmpty()) {
            return Collections.emptyList();
        }
        return Arrays.stream(str.split(","))
                .map(Long::parseLong)
                .collect(Collectors.toList());
    }
}
