package com.shringara.interiors.repository;

import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PessimisticLockQueryTest {
    @Test
    void paymentLockUsesPlainForUpdateOnPhysicalPaymentTable() throws Exception {
        assertNativeLockQuery(PaymentRepository.class, "findByRazorpayOrderIdForUpdate",
                "select * from payments where razorpay_order_id = :orderid for update");
    }

    @Test
    void productLockUsesPlainForUpdateOnPhysicalProductTable() throws Exception {
        assertNativeLockQuery(ProductRepository.class, "findByIdForUpdate",
                "select * from products where product_id = :id for update");
    }

    @Test
    void orderLocksUsePlainForUpdateOnPhysicalOrderTable() throws Exception {
        assertNativeLockQuery(OrderRepository.class, "findByIdForUpdate",
                "select * from orders where order_id = :id for update");
        assertNativeLockQuery(OrderRepository.class, "findByIdAndUserIdForUpdate",
                "select * from orders where order_id = :id and user_id = :userid for update");

        Method scopedOrderLock = OrderRepository.class.getMethod("findByIdAndUserIdForUpdate", Long.class, Long.class);
        EntityGraph entityGraph = scopedOrderLock.getAnnotation(EntityGraph.class);
        assertTrue(entityGraph != null, "the customer-scoped order lock must retain its EntityGraph");
        assertTrue(java.util.Arrays.asList(entityGraph.attributePaths()).contains("items"),
                "the customer-scoped order lock must retain eager order-item loading");
    }

    @Test
    void couponLockUsesPlainForUpdateOnPhysicalCouponTable() throws Exception {
        assertNativeLockQuery(CouponRepository.class, "findByCodeForUpdate",
                "select * from coupons where upper(coupon_code) = upper(:code) for update");
    }

    private void assertNativeLockQuery(Class<?> repositoryType, String methodName, String expectedSql)
            throws NoSuchMethodException {
        Method method = repositoryMethod(repositoryType, methodName);
        Query query = method.getAnnotation(Query.class);

        assertTrue(query != null && query.nativeQuery(), methodName + " must use native SQL");
        assertFalse(method.isAnnotationPresent(Lock.class), methodName + " must not add Hibernate's alias-scoped lock clause");
        String normalizedSql = query.value().replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
        assertTrue(normalizedSql.contains(" for update"), methodName + " must retain row locking");
        assertTrue(normalizedSql.equals(expectedSql),
                methodName + " must use the expected table and mapped columns");
    }

    private Method repositoryMethod(Class<?> repositoryType, String methodName) throws NoSuchMethodException {
        return switch (repositoryType.getSimpleName() + "." + methodName) {
            case "PaymentRepository.findByRazorpayOrderIdForUpdate", "CouponRepository.findByCodeForUpdate" ->
                    repositoryType.getMethod(methodName, String.class);
            case "ProductRepository.findByIdForUpdate", "OrderRepository.findByIdForUpdate" ->
                    repositoryType.getMethod(methodName, Long.class);
            case "OrderRepository.findByIdAndUserIdForUpdate" ->
                    repositoryType.getMethod(methodName, Long.class, Long.class);
            default -> throw new NoSuchMethodException(repositoryType.getName() + "." + methodName);
        };
    }
}
