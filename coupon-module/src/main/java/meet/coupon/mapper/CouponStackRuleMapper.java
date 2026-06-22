package meet.coupon.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import meet.coupon.entity.CouponStackRule;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface CouponStackRuleMapper extends BaseMapper<CouponStackRule> {

    @Select("SELECT * FROM coupon_stack_rule WHERE template_id = #{templateId}")
    CouponStackRule selectByTemplateId(@Param("templateId") Long templateId);

    @Select("SELECT * FROM coupon_stack_rule WHERE FIND_IN_SET(#{couponType}, can_stack_types)")
    List<CouponStackRule> selectByCanStackType(@Param("couponType") Integer couponType);
}
