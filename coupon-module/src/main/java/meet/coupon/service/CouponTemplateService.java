package meet.coupon.service;

import com.baomidou.mybatisplus.extension.service.IService;
import meet.coupon.entity.CouponTemplate;

import java.util.List;

public interface CouponTemplateService extends IService<CouponTemplate> {

    /**
     * 创建券模板
     */
    Long createTemplate(CouponTemplate template);

    /**
     * 状态机流转
     */
    boolean transitionStatus(Long id, int targetStatus);

    /**
     * 预热模板缓存
     */
    void preloadTemplateCache(Long templateId);

    /**
     * 获取有效模板列表
     */
    List<CouponTemplate> listActiveTemplates();

    /**
     * 根据 ID 查询模板
     */
    CouponTemplate getTemplateById(Long templateId);
}
