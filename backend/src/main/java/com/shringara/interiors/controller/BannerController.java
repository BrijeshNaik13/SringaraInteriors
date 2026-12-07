package com.shringara.interiors.controller;
import com.shringara.interiors.dto.BannerResponse;
import com.shringara.interiors.service.ContentManagementService;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController @RequestMapping("/api/banners")
public class BannerController {
    private final ContentManagementService content;
    public BannerController(ContentManagementService content) { this.content=content; }
    @GetMapping public List<BannerResponse> list() { return content.customerBanners(); }
}
