package meet.coupon.controller;

import meet.coupon.entity.CouponTemplate;
import meet.coupon.enums.TemplateStatus;
import meet.coupon.service.CouponTemplateService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/coupon/template")
public class CouponTemplateController {

    private final CouponTemplateService templateService;

    public CouponTemplateController(CouponTemplateService templateService) {
        this.templateService = templateService;
    }

    @PostMapping
    public ResponseEntity<Long> create(@RequestBody CouponTemplate template) {
        Long id = templateService.createTemplate(template);
        return ResponseEntity.ok(id);
    }

    @GetMapping("/{id}")
    public ResponseEntity<CouponTemplate> getById(@PathVariable Long id) {
        CouponTemplate template = templateService.getById(id);
        return template != null ? ResponseEntity.ok(template) : ResponseEntity.notFound().build();
    }

    @PostMapping("/{id}/status")
    public ResponseEntity<Boolean> transitionStatus(
            @PathVariable Long id,
            @RequestParam int status) {
        boolean success = templateService.transitionStatus(id, status);
        return ResponseEntity.ok(success);
    }

    @GetMapping("/active")
    public ResponseEntity<List<CouponTemplate>> listActive() {
        return ResponseEntity.ok(templateService.listActiveTemplates());
    }

    @PostMapping("/{id}/preload")
    public ResponseEntity<Void> preloadCache(@PathVariable Long id) {
        templateService.preloadTemplateCache(id);
        return ResponseEntity.ok().build();
    }
}
