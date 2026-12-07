package com.shringara.interiors.controller;
import com.shringara.interiors.dto.*;
import com.shringara.interiors.service.ContentManagementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController @RequestMapping("/api/admin")
public class AdminContentController {
    private final ContentManagementService content;
    public AdminContentController(ContentManagementService content) { this.content=content; }
    @GetMapping("/collections") public List<CollectionResponse> collections(@RequestParam(required=false) String q,@RequestParam(required=false) Boolean active) { return content.adminCollections(q,active); }
    @GetMapping("/collections/{id}") public CollectionResponse collection(@PathVariable Long id) { return content.getCollection(id); }
    @PostMapping("/collections") @ResponseStatus(HttpStatus.CREATED) public CollectionResponse createCollection(@Valid @RequestBody CollectionWriteRequest body) { return content.createCollection(body); }
    @PutMapping("/collections/{id}") public CollectionResponse updateCollection(@PathVariable Long id,@Valid @RequestBody CollectionWriteRequest body) { return content.updateCollection(id,body); }
    @PatchMapping("/collections/{id}/status") public CollectionResponse collectionStatus(@PathVariable Long id,@RequestBody Status body) { return content.collectionStatus(id,body.active()); }
    @DeleteMapping("/collections/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteCollection(@PathVariable Long id) { content.deleteCollection(id); }
    @GetMapping("/banners") public List<BannerResponse> banners(@RequestParam(required=false) String q,@RequestParam(required=false) Boolean active) { return content.adminBanners(q,active); }
    @PostMapping("/banners") @ResponseStatus(HttpStatus.CREATED) public BannerResponse createBanner(@Valid @RequestBody BannerWriteRequest body) { return content.createBanner(body); }
    @PutMapping("/banners/{id}") public BannerResponse updateBanner(@PathVariable Long id,@Valid @RequestBody BannerWriteRequest body) { return content.updateBanner(id,body); }
    @PatchMapping("/banners/{id}/status") public BannerResponse bannerStatus(@PathVariable Long id,@RequestBody Status body) { return content.bannerStatus(id,body.active()); }
    @DeleteMapping("/banners/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteBanner(@PathVariable Long id) { content.deleteBanner(id); }
    public record Status(boolean active) {}
}
