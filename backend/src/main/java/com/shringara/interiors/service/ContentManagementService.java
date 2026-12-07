package com.shringara.interiors.service;

import com.shringara.interiors.dto.*;
import com.shringara.interiors.entity.*;
import com.shringara.interiors.repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class ContentManagementService {
    private final CollectionRepository collections;
    private final BannerRepository banners;
    private final ProductRepository products;
    public ContentManagementService(CollectionRepository collections, BannerRepository banners, ProductRepository products) {
        this.collections=collections; this.banners=banners; this.products=products;
    }
    public List<CollectionResponse> customerCollections() { return collections.findAllByActiveOrderByDisplayOrderAsc(true).stream().map(this::collectionResponse).toList(); }
    public List<CollectionResponse> adminCollections(String q, Boolean active) {
        List<com.shringara.interiors.entity.Collection> all = collections.findAllByOrderByDisplayOrderAsc();
        return all.stream().filter(c -> q==null || q.isBlank() || c.getName().toLowerCase().contains(q.trim().toLowerCase()))
                .filter(c -> active==null || c.isActive()==active).map(this::collectionResponse).toList();
    }
    public CollectionResponse getCollection(Long id) { return collectionResponse(collections.findById(id).orElseThrow(() -> new EntityNotFoundException("Collection not found."))); }
    @Transactional public CollectionResponse createCollection(CollectionWriteRequest body) {
        var collection = new com.shringara.interiors.entity.Collection("", "", "https://invalid.example", 1, true);
        apply(collection, body); return collectionResponse(collections.save(collection));
    }
    @Transactional public CollectionResponse updateCollection(Long id, CollectionWriteRequest body) {
        var collection=collections.findById(id).orElseThrow(() -> new EntityNotFoundException("Collection not found."));
        apply(collection, body); return collectionResponse(collection);
    }
    @Transactional public void deleteCollection(Long id) {
        var collection=collections.findById(id).orElseThrow(() -> new EntityNotFoundException("Collection not found.")); collections.delete(collection);
    }
    @Transactional public CollectionResponse collectionStatus(Long id, boolean active) {
        var c=collections.findById(id).orElseThrow(() -> new EntityNotFoundException("Collection not found."));
        c.update(c.getName(),c.getDescription(),c.getImageUrl(),c.getDisplayOrder(),active,c.getProducts()); return collectionResponse(c);
    }
    public List<BannerResponse> customerBanners() { return banners.findPublicActive(Instant.now()).stream().map(this::bannerResponse).toList(); }
    public List<BannerResponse> adminBanners(String q, Boolean active) {
        return banners.findAllByOrderByDisplayOrderAsc().stream().filter(b -> q==null || q.isBlank() || b.getTitle().toLowerCase().contains(q.trim().toLowerCase()))
                .filter(b -> active==null || b.isActive()==active).map(this::bannerResponse).toList();
    }
    @Transactional public BannerResponse createBanner(BannerWriteRequest body) { validateBanner(body); Banner b=new Banner(); apply(b,body); return bannerResponse(banners.save(b)); }
    @Transactional public BannerResponse updateBanner(Long id,BannerWriteRequest body) {
        validateBanner(body); Banner b=banners.findById(id).orElseThrow(()->new EntityNotFoundException("Banner not found.")); apply(b,body); return bannerResponse(b);
    }
    @Transactional public BannerResponse bannerStatus(Long id,boolean active) {
        Banner b=banners.findById(id).orElseThrow(()->new EntityNotFoundException("Banner not found."));
        b.update(b.getTitle(),b.getSubtitle(),b.getImageUrl(),b.getButtonText(),b.getDestinationUrl(),b.getDisplayOrder(),b.getStartsAt(),b.getEndsAt(),active); return bannerResponse(b);
    }
    @Transactional public void deleteBanner(Long id) { banners.delete(banners.findById(id).orElseThrow(()->new EntityNotFoundException("Banner not found."))); }
    private void apply(com.shringara.interiors.entity.Collection c, CollectionWriteRequest body) {
        Set<Product> related=body.productIds()==null||body.productIds().isEmpty()?Set.of():products.findAllById(body.productIds()).stream().collect(Collectors.toSet());
        if(body.productIds()!=null && related.size()!=body.productIds().stream().distinct().count()) throw new EntityNotFoundException("One or more selected products were not found.");
        c.update(body.name().trim(),body.description().trim(),checkedUrl(body.imageUrl()),body.displayOrder(),body.active(),related);
    }
    private void apply(Banner b,BannerWriteRequest body) { b.update(body.title().trim(),body.subtitle()==null?null:body.subtitle().trim(),checkedUrl(body.imageUrl()),body.buttonText().trim(),checkedUrl(body.destinationUrl()),body.displayOrder(),body.startsAt(),body.endsAt(),body.active()); }
    private void validateBanner(BannerWriteRequest body) {
        if(body.startsAt()!=null && body.endsAt()!=null && body.endsAt().isBefore(body.startsAt())) throw new IllegalArgumentException("Banner end date must be on or after its start date.");
        checkedUrl(body.imageUrl());
        String destination=body.destinationUrl().trim();
        if(!(destination.startsWith("/") || destination.startsWith("https://"))) throw new IllegalArgumentException("Banner destination must be an internal path or secure https URL.");
        if(destination.startsWith("//")) throw new IllegalArgumentException("Banner destination must be an internal path or secure https URL.");
    }
    private String checkedUrl(String value) {
        String v=value.trim(); URI uri=URI.create(v);
        if(!("https".equalsIgnoreCase(uri.getScheme()) || v.startsWith("/")) || v.startsWith("//")) throw new IllegalArgumentException("Use an https image URL or an internal path.");
        return v;
    }
    private CollectionResponse collectionResponse(com.shringara.interiors.entity.Collection c) { return new CollectionResponse(c.getId(),c.getName(),c.getDescription(),c.getImageUrl(),c.getDisplayOrder(),c.isActive(),c.getProducts().stream().map(Product::getId).sorted().toList(),c.getCreatedAt()); }
    private BannerResponse bannerResponse(Banner b) { return new BannerResponse(b.getId(),b.getTitle(),b.getSubtitle(),b.getImageUrl(),b.getButtonText(),b.getDestinationUrl(),b.getDisplayOrder(),b.getStartsAt(),b.getEndsAt(),b.isActive(),b.getCreatedAt()); }
}
