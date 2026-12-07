package com.shringara.interiors.entity;
import jakarta.persistence.*;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.Instant;
@Entity @Table(name="store_settings")
public class StoreSettings {
 @Id private Integer id=1;
 @Column(name="store_name",nullable=false,length=160) private String storeName="Shringara Interiors";
 @Column(length=1000) private String description="";
 @Column(name="logo_url",length=2048) private String logoUrl;
 @Column(name="contact_email",nullable=false,length=254) private String contactEmail="hello@shringara.example";
 @Column(name="contact_phone",length=32) private String contactPhone="";
 @Column(name="store_address",length=1000) private String address="";
 @Column(nullable=false,length=3) private String currency="INR";
 @Column(name="tax_percent",nullable=false,precision=5,scale=2) private BigDecimal taxPercent=BigDecimal.ZERO;
 @Column(name="shipping_charge",nullable=false,precision=12,scale=2) private BigDecimal shippingCharge=new BigDecimal("350.00");
 @Column(name="free_shipping_threshold",nullable=false,precision=12,scale=2) private BigDecimal freeShippingThreshold=new BigDecimal("5000.00");
 @Column(name="estimated_delivery_min_days",nullable=false) private int deliveryMinDays=5;
 @Column(name="estimated_delivery_max_days",nullable=false) private int deliveryMaxDays=8;
 @Column(name="instagram_url",length=2048) private String instagramUrl;
 @Column(name="facebook_url",length=2048) private String facebookUrl;
 @Column(name="pinterest_url",length=2048) private String pinterestUrl;
 @Column(name="is_open",nullable=false) private boolean open=true;
 @UpdateTimestamp @Column(name="updated_at",nullable=false) private Instant updatedAt;
 public StoreSettings(){}
 public Integer getId(){return id;} public String getStoreName(){return storeName;} public String getDescription(){return description;} public String getLogoUrl(){return logoUrl;} public String getContactEmail(){return contactEmail;} public String getContactPhone(){return contactPhone;} public String getAddress(){return address;} public String getCurrency(){return currency;} public BigDecimal getTaxPercent(){return taxPercent;} public BigDecimal getShippingCharge(){return shippingCharge;} public BigDecimal getFreeShippingThreshold(){return freeShippingThreshold;} public int getDeliveryMinDays(){return deliveryMinDays;} public int getDeliveryMaxDays(){return deliveryMaxDays;} public String getInstagramUrl(){return instagramUrl;} public String getFacebookUrl(){return facebookUrl;} public String getPinterestUrl(){return pinterestUrl;} public boolean isOpen(){return open;} public Instant getUpdatedAt(){return updatedAt;}
 public void update(String n,String d,String logo,String email,String phone,String address,BigDecimal tax,BigDecimal ship,BigDecimal threshold,int min,int max,String instagram,String facebook,String pinterest,boolean open){this.storeName=n;this.description=d;this.logoUrl=logo;this.contactEmail=email;this.contactPhone=phone;this.address=address;this.taxPercent=tax;this.shippingCharge=ship;this.freeShippingThreshold=threshold;this.deliveryMinDays=min;this.deliveryMaxDays=max;this.instagramUrl=instagram;this.facebookUrl=facebook;this.pinterestUrl=pinterest;this.open=open;this.currency="INR";}
}
