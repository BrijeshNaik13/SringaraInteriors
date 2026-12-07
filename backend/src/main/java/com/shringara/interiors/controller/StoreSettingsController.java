package com.shringara.interiors.controller;
import com.shringara.interiors.entity.StoreSettings;
import com.shringara.interiors.repository.StoreSettingsRepository;
import jakarta.validation.Valid; import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus; import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
@RestController @RequestMapping("/api/store-settings")
public class StoreSettingsController {
 private final StoreSettingsRepository repo;
 public StoreSettingsController(StoreSettingsRepository repo){this.repo=repo;}
 @GetMapping public StoreSettings get(){return repo.findById(1).orElseThrow(()->new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"Store settings are not initialized."));}
 @PutMapping @ResponseStatus(HttpStatus.OK) public StoreSettings update(@Valid @RequestBody Write body){var x=repo.findById(1).orElseGet(StoreSettings::new);x.update(body.storeName().trim(),body.description().trim(),url(body.logoUrl()),body.contactEmail().trim(),body.contactPhone().trim(),body.address().trim(),body.taxPercent(),body.shippingCharge(),body.freeShippingThreshold(),body.deliveryMinDays(),body.deliveryMaxDays(),url(body.instagramUrl()),url(body.facebookUrl()),url(body.pinterestUrl()),body.open());return repo.save(x);}
 private String url(String s){if(s==null||s.isBlank())return null;String v=s.trim();if(!v.startsWith("https://"))throw new IllegalArgumentException("Links must use https.");return v;}
 public record Write(@NotBlank @Size(max=160) String storeName,@NotNull @Size(max=1000) String description,@Size(max=2048) String logoUrl,@NotBlank @Email @Size(max=254) String contactEmail,@NotNull @Size(max=32) String contactPhone,@NotNull @Size(max=1000) String address,@NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal taxPercent,@NotNull @DecimalMin("0") BigDecimal shippingCharge,@NotNull @DecimalMin("0") BigDecimal freeShippingThreshold,@Min(1) @Max(60) int deliveryMinDays,@Min(1) @Max(90) int deliveryMaxDays,@Size(max=2048) String instagramUrl,@Size(max=2048) String facebookUrl,@Size(max=2048) String pinterestUrl,@NotNull Boolean open){@AssertTrue public boolean isDeliveryRangeValid(){return deliveryMaxDays>=deliveryMinDays;}}
}
