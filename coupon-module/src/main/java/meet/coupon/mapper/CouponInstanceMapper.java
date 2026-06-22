package meet.coupon.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import meet.coupon.entity.CouponInstance;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface CouponInstanceMapper extends BaseMapper<CouponInstance> {

    @Select("SELECT COUNT(1) FROM ${tableName} WHERE request_id = #{requestId}")
    boolean existsByRequestId(@Param("tableName") String tableName, @Param("requestId") String requestId);

    @Insert("INSERT INTO ${tableName} (id, user_id, template_id, activity_id, status, order_id, request_id, channel, create_time, use_time, expire_time, update_time) " +
            "VALUES (#{instance.id}, #{instance.userId}, #{instance.templateId}, #{instance.activityId}, #{instance.status}, #{instance.orderId}, #{instance.requestId}, #{instance.channel}, #{instance.createTime}, #{instance.useTime}, #{instance.expireTime}, #{instance.updateTime})")
    int insertWithTable(@Param("tableName") String tableName, @Param("instance") CouponInstance instance);

    @Update("UPDATE ${tableName} SET status = #{newStatus}, order_id = #{orderId}, use_time = #{useTime}, update_time = NOW(3) " +
            "WHERE id = #{id} AND user_id = #{userId} AND status = #{currentStatus}")
    int updateStatus(@Param("tableName") String tableName, @Param("id") Long id, @Param("userId") Long userId,
                     @Param("currentStatus") int currentStatus, @Param("newStatus") int newStatus,
                     @Param("orderId") Long orderId, @Param("useTime") LocalDateTime useTime);

    @Update("UPDATE ${tableName} SET status = 0, order_id = NULL, update_time = NOW(3) " +
            "WHERE id = #{id} AND user_id = #{userId} AND status = #{currentStatus}")
    int updateStatusToUnused(@Param("tableName") String tableName, @Param("id") Long id, @Param("userId") Long userId,
                              @Param("currentStatus") int currentStatus, @Param("useTime") LocalDateTime useTime);

    @Update("UPDATE ${tableName} SET status = 4, update_time = NOW(3) " +
            "WHERE id = #{id} AND user_id = #{userId} AND status = #{currentStatus}")
    int updateStatusToRefunded(@Param("tableName") String tableName, @Param("id") Long id, @Param("userId") Long userId,
                                @Param("currentStatus") int currentStatus, @Param("useTime") LocalDateTime useTime);

    @Select("SELECT * FROM ${tableName} WHERE user_id = #{userId} AND status = #{status} ORDER BY create_time DESC")
    List<CouponInstance> selectByUser(@Param("tableName") String tableName, @Param("userId") Long userId, @Param("status") Integer status);

    @Select("SELECT * FROM coupon_instance WHERE order_id = #{orderId} AND status = #{status}")
    List<CouponInstance> selectByOrderId(@Param("orderId") Long orderId, @Param("status") int status);

    @Select("SELECT COUNT(1) FROM ${tableName} WHERE user_id = #{userId} AND template_id = #{templateId}")
    int countByUserAndTemplate(@Param("tableName") String tableName, @Param("userId") Long userId, @Param("templateId") Long templateId);

    @Update("UPDATE ${tableName} SET status = 4, update_time = NOW(3) WHERE status = 0 AND expire_time < #{now} LIMIT 1000")
    int expireScan(@Param("tableName") String tableName, @Param("now") LocalDateTime now);
}
