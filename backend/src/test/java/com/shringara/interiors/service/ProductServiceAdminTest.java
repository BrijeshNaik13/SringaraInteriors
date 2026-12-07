package com.shringara.interiors.service;

import com.shringara.interiors.dto.ProductWriteRequest;
import com.shringara.interiors.entity.Category;
import com.shringara.interiors.entity.Product;
import com.shringara.interiors.entity.ProductStatus;
import com.shringara.interiors.service.AdminService;
import com.shringara.interiors.repository.CategoryRepository;
import com.shringara.interiors.repository.OrderItemRepository;
import com.shringara.interiors.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProductServiceAdminTest {
    private ProductRepository products;
    private CategoryRepository categories;
    private OrderItemRepository orderItems;
    private ProductService service;

    @BeforeEach void setup() {
        products=mock(ProductRepository.class); categories=mock(CategoryRepository.class); orderItems=mock(OrderItemRepository.class);
        service=new ProductService(products,categories,orderItems);
    }

    @Test void duplicateSkuReturnsConflict() {
        when(products.existsBySkuIgnoreCase("SKU-1")).thenReturn(true);
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.create(request(5)));
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());
        verifyNoInteractions(categories);
    }

    @Test void updateKeepsInventoryStock() {
        Product product=mock(Product.class); Category category=mock(Category.class);
        when(products.findById(9L)).thenReturn(Optional.of(product));
        when(products.existsBySkuIgnoreCaseAndIdNot("SKU-1",9L)).thenReturn(false);
        when(categories.findById(2L)).thenReturn(Optional.of(category));
        when(product.getStock()).thenReturn(17);
        when(product.getImages()).thenReturn(List.of());
        when(product.getCategory()).thenReturn(category);
        when(category.getId()).thenReturn(2L); when(category.getName()).thenReturn("Living");
        when(product.getSku()).thenReturn("SKU-1"); when(product.getName()).thenReturn("Lamp");
        when(product.getPrice()).thenReturn(BigDecimal.TEN); when(product.getRating()).thenReturn(BigDecimal.ZERO);
        when(product.getStatus()).thenReturn(ProductStatus.ACTIVE);
        when(product.isNew()).thenReturn(false); when(product.isFeatured()).thenReturn(false);
        service.update(9L,request(2));
        verify(product).update(eq(category),eq("SKU-1"),eq("Lamp"),anyString(),eq(BigDecimal.TEN),eq(BigDecimal.ZERO),eq(17),eq("Wood"),eq("10 x 10"),eq("Wipe clean"),eq(false),eq(false),eq(ProductStatus.ACTIVE));
    }

    @Test void updateResponseContainsTheChangedEntityName() {
        Category category=new Category("Living","","/living.jpg");
        Product product=new Product(category,"SKU-1","Old name","Description",BigDecimal.TEN,BigDecimal.ZERO,17,"Wood","10 x 10","Wipe clean",false,false);
        when(products.findById(9L)).thenReturn(Optional.of(product));
        when(products.existsBySkuIgnoreCaseAndIdNot("SKU-1",9L)).thenReturn(false);
        when(categories.findById(2L)).thenReturn(Optional.of(category));

        var response=service.update(9L,request(2));

        assertEquals("Lamp",response.name());
        assertEquals("Lamp",product.getName());
        assertEquals(17,product.getStock());
    }

    @Test void adminProductMutationsOverrideClassReadOnlyTransaction() throws Exception {
        assertTrue(AdminService.class.getAnnotation(Transactional.class).readOnly());
        for (var method : List.of(
                AdminService.class.getMethod("createProduct",ProductWriteRequest.class),
                AdminService.class.getMethod("updateProduct",long.class,ProductWriteRequest.class),
                AdminService.class.getMethod("productStatus",long.class,ProductStatus.class),
                AdminService.class.getMethod("deleteProduct",long.class))) {
            Transactional transaction=method.getAnnotation(Transactional.class);
            assertNotNull(transaction,method.getName()+" must define its write transaction");
            assertFalse(transaction.readOnly(),method.getName()+" must not inherit read-only mode");
        }
    }

    @Test void deleteReferencedByOrderReturnsConflict() {
        when(products.existsById(9L)).thenReturn(true); when(orderItems.existsByProductId(9L)).thenReturn(true);
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.delete(9L));
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());
        verify(products,never()).deleteById(anyLong());
    }

    @Test void missingAdminProductReturnsNotFound() {
        when(products.findById(404L)).thenReturn(Optional.empty());
        ResponseStatusException error=assertThrows(ResponseStatusException.class,()->service.adminGet(404L));
        assertEquals(HttpStatus.NOT_FOUND,error.getStatusCode());
    }

    private ProductWriteRequest request(int stock) {
        return new ProductWriteRequest(2L,"SKU-1","Lamp","Description",BigDecimal.TEN,stock,BigDecimal.ZERO,"Wood","10 x 10","Wipe clean",false,false,List.of("/lamp.jpg"),ProductStatus.ACTIVE);
    }
}
