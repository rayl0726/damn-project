package meet.coupon.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import meet.coupon.entity.CouponTemplate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface CouponTemplateMapper extends BaseMapper<CouponTemplate> {

    @Update("UPDATE coupon_template SET status = #{status}, update_time = NOW(3) WHERE id = #{id} AND status = #{currentStatus}")
    int updateStatus(@Param("id") Long id, @Param("currentStatus") int currentStatus, @Param("status") int status);

    @Select("SELECT * FROM coupon_template WHERE status = #{status} ORDER BY id DESC")
    List<CouponTemplate> selectByStatus(@Param("status") int status);
}
