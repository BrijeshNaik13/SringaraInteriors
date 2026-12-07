package com.shringara.interiors.controller;

import com.shringara.interiors.entity.OrderStatus;
import com.shringara.interiors.entity.ProductStatus;
import com.shringara.interiors.entity.PaymentStatus;
import com.shringara.interiors.entity.AccountStatus;
import com.shringara.interiors.entity.User;
import com.shringara.interiors.dto.ProductWriteRequest;
import com.shringara.interiors.dto.CategoryWriteRequest;
import com.shringara.interiors.service.AdminService;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ContentDisposition;
import org.springframework.http.ResponseEntity;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;

@RestController @Validated @RequestMapping("/api/admin")
public class AdminController {
    private final AdminService admin;
    public AdminController(AdminService admin){this.admin=admin;}
    @GetMapping("/dashboard") public Map<String,Object> dashboard(){return admin.dashboard();}
    @GetMapping("/products") public Map<String,Object> products(@RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) int size,@RequestParam(required=false) String q,@RequestParam(required=false) Long categoryId,@RequestParam(required=false) ProductStatus status,@RequestParam(required=false) Boolean featured,@RequestParam(required=false) Boolean newArrival,@RequestParam(defaultValue="all") @jakarta.validation.constraints.Pattern(regexp="all|in|low|out") String stock){return admin.productPage(page,Math.min(size,100),q,categoryId,status,featured,newArrival,stock);}
    @GetMapping("/products/{id}") public Object getProduct(@PathVariable long id){return admin.getProduct(id);}
    @PostMapping("/products") @ResponseStatus(HttpStatus.CREATED) public Object createProduct(@Valid @RequestBody ProductWriteRequest body){return admin.createProduct(body);}
    @PutMapping("/products/{id}") public Object updateProduct(@PathVariable long id,@Valid @RequestBody ProductWriteRequest body){return admin.updateProduct(id,body);}
    @PatchMapping("/products/{id}/status") public Object productStatus(@PathVariable long id,@Valid @RequestBody ProductStatusRequest body){return admin.productStatus(id,body.status());}
    @DeleteMapping("/products/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteProduct(@PathVariable long id){admin.deleteProduct(id);}
    @GetMapping("/categories") public Object categories(@RequestParam(required=false) String q){return admin.categoryList(q);}
    @PostMapping("/categories") @ResponseStatus(HttpStatus.CREATED) public Object createCategory(@Valid @RequestBody CategoryWriteRequest body){return admin.createCategory(body);}
    @PutMapping("/categories/{id}") public Object updateCategory(@PathVariable long id,@Valid @RequestBody CategoryWriteRequest body){return admin.updateCategory(id,body);}
    @PatchMapping("/categories/{id}/status") public Object categoryStatus(@PathVariable long id,@Valid @RequestBody CategoryStatusRequest body){return admin.categoryStatus(id,body.active());}
    @DeleteMapping("/categories/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteCategory(@PathVariable long id){admin.deleteCategory(id);}
    @GetMapping("/inventory") public Map<String,Object> inventory(@RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) int size,@RequestParam(defaultValue="all") @jakarta.validation.constraints.Pattern(regexp="all|in|low|out") String filter,@RequestParam(required=false) String q,@RequestParam(defaultValue="stockAsc") @jakarta.validation.constraints.Pattern(regexp="name|stockAsc|stockDesc|sku|updatedDesc") String sort,@RequestParam(required=false) Long categoryId){return admin.inventory(page,Math.min(size,100),filter,q,sort,categoryId);}
    @PatchMapping("/inventory/{id}") public Map<String,Object> stock(@PathVariable long id,@Valid @RequestBody StockRequest body){return body.adjustment()!=null?admin.adjustStock(id,body.adjustment()):admin.setStock(id,body.stock());}
    @GetMapping("/orders") public Map<String,Object> orders(@RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) int size,@RequestParam(required=false) OrderStatus status){return admin.orderPage(page,Math.min(size,100),status);}
    @PatchMapping("/orders/{id}/status") public Map<String,Object> orderStatus(@PathVariable long id,@Valid @RequestBody StatusRequest body){return admin.updateOrder(id,body.status());}
    @PatchMapping("/orders/{id}/delivery") public Map<String,Object> delivery(@PathVariable long id,@Valid @RequestBody DeliveryRequest body){return admin.updateDelivery(id,body);}
    @GetMapping("/orders/{id}/delivery-history") public Object deliveryHistory(@PathVariable long id){return admin.deliveryHistory(id);}
    @GetMapping("/customers") public Map<String,Object> customers(@RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) int size,@RequestParam(required=false) String q,@RequestParam(required=false) AccountStatus status,@RequestParam(defaultValue="registeredDesc") @jakarta.validation.constraints.Pattern(regexp="registeredAsc|registeredDesc") String sort){return admin.customerPage(page,Math.min(size,100),q,status,sort);}
    @GetMapping("/customers/{id}") public Map<String,Object> customer(@PathVariable @Min(1) long id){return admin.customerDetails(id);}
    @GetMapping("/customers/{id}/orders") public Map<String,Object> customerOrders(@PathVariable @Min(1) long id,@RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) int size){return admin.customerOrders(id,page,Math.min(size,100));}
    @PatchMapping("/customers/{id}/status") public Map<String,Object> customerStatus(@PathVariable @Min(1) long id,@Valid @RequestBody CustomerStatusRequest body,@AuthenticationPrincipal User administrator){return admin.customerStatus(id,body.active(),administrator);}
    @GetMapping("/payments") public Map<String,Object> payments(@RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) int size){return admin.paymentPage(page,Math.min(size,100));}
    @GetMapping("/revenue") public Map<String,Object> revenue(){return admin.revenue();}
    @GetMapping("/revenue/summary") public Map<String,Object> revenueSummary(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){return admin.revenueSummary(from,to);}
    @GetMapping("/revenue/daily") public Object dailyRevenue(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){return admin.dailyRevenue(from,to);}
    @GetMapping("/revenue/monthly") public Object monthlyRevenue(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){return admin.monthlyRevenue(from,to);}
    @GetMapping("/revenue/sales") public Map<String,Object> revenueSales(@RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) int size,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,@RequestParam(required=false) String q,@RequestParam(required=false) PaymentStatus paymentStatus,@RequestParam(required=false) OrderStatus orderStatus){return admin.salesPage(page,Math.min(size,100),from,to,q,paymentStatus,orderStatus);}
    @GetMapping("/analytics/overview") public Map<String,Object> analyticsOverview(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){return admin.analyticsOverview(from,to);}
    @GetMapping("/analytics/products") public Map<String,Object> analyticsProducts(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){return admin.analyticsProducts(from,to);}
    @GetMapping("/analytics/categories") public Object analyticsCategories(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){return admin.analyticsCategories(from,to);}
    @GetMapping("/analytics/customers") public Map<String,Object> analyticsCustomers(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){return admin.analyticsCustomers(from,to);}
    @GetMapping("/analytics/orders") public Map<String,Object> analyticsOrders(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){return admin.analyticsOrders(from,to);}
    @GetMapping("/reports/{type}") public ResponseEntity<byte[]> report(@PathVariable String type,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to){String csv=admin.csvReport(type,from,to);var headers=new HttpHeaders();headers.setContentType(new MediaType("text","csv",StandardCharsets.UTF_8));headers.setContentDisposition(ContentDisposition.attachment().filename("shringara-"+type+".csv").build());return new ResponseEntity<>(csv.getBytes(StandardCharsets.UTF_8),headers,HttpStatus.OK);}
    public record StockRequest(@Min(0) Integer stock,Integer adjustment){@jakarta.validation.constraints.AssertTrue(message="Provide either stock or adjustment, but not both.") public boolean isValid(){return (stock==null) != (adjustment==null);}}
    public record StatusRequest(@NotNull OrderStatus status){}
    public record DeliveryRequest(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp="PROCESSING|PACKED|SHIPPED|OUT_FOR_DELIVERY|DELIVERED|DELIVERY_FAILED") String status,@jakarta.validation.constraints.Size(max=100) String trackingNumber,@jakarta.validation.constraints.Size(max=120) String courierName,@DateTimeFormat(iso=DateTimeFormat.ISO.DATE_TIME) java.time.Instant estimatedDeliveryAt){}
    public record ProductStatusRequest(@NotNull ProductStatus status){}
    public record CategoryStatusRequest(@NotNull Boolean active){}
    public record CustomerStatusRequest(@NotNull Boolean active){}
}
