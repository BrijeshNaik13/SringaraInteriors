package com.shringara.interiors.controller;

import com.shringara.interiors.dto.CollectionResponse;
import com.shringara.interiors.service.ContentManagementService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/collections")
public class CollectionController {
    private final ContentManagementService content;
    public CollectionController(ContentManagementService content) { this.content = content; }
    @GetMapping public List<CollectionResponse> list() { return content.customerCollections(); }
}
