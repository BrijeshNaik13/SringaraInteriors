package com.shringara.interiors.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Database-backed aggregates shared by the admin revenue, analytics, and report views. */
@Repository
public class AdminReportRepository {
    @PersistenceContext private EntityManager entityManager;

    public BigDecimal revenue(Instant from, Instant until) {
        var sql = new StringBuilder("select coalesce(sum(o.total_amount),0) from orders o where o.order_status<>'CANCELLED' and exists (select 1 from payments p where p.order_id=o.order_id and p.payment_status='SUCCESS'");
        var params = new LinkedHashMap<String,Object>();
        range(sql, params, "p.updated_at", from, until);sql.append(")");
        return (BigDecimal) query(sql.toString(), params).getSingleResult();
    }

    public long successfulOrders(Instant from, Instant until) {
        var sql = new StringBuilder("select count(distinct o.order_id) from payments p join orders o on o.order_id=p.order_id where p.payment_status='SUCCESS' and o.order_status<>'CANCELLED'");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"p.updated_at",from,until);
        return ((Number)query(sql.toString(),params).getSingleResult()).longValue();
    }

    public long paymentCount(String status, Instant from, Instant until) {
        var sql = new StringBuilder("select count(*) from payments p where p.payment_status=:status");
        var params = new LinkedHashMap<String,Object>(); params.put("status",status); range(sql,params,"p.updated_at",from,until);
        return ((Number)query(sql.toString(),params).getSingleResult()).longValue();
    }

    public long cancelledOrders(Instant from, Instant until) {
        var sql = new StringBuilder("select count(*) from orders o where o.order_status='CANCELLED'");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"o.created_at",from,until);
        return ((Number)query(sql.toString(),params).getSingleResult()).longValue();
    }

    public long orderCount(Instant from, Instant until) {
        var sql = new StringBuilder("select count(*) from orders o where 1=1");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"o.created_at",from,until);
        return ((Number)query(sql.toString(),params).getSingleResult()).longValue();
    }

    public long customerCount(Instant from, Instant until) {
        var sql = new StringBuilder("select count(*) from users u where u.role='CUSTOMER'");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"u.created_at",from,until);
        return ((Number)query(sql.toString(),params).getSingleResult()).longValue();
    }

    public BigDecimal customerSpend(Long userId) {
        return (BigDecimal)query("select coalesce(sum(o.total_amount),0) from orders o where o.user_id=:userId and o.order_status<>'CANCELLED' and exists (select 1 from payments p where p.order_id=o.order_id and p.payment_status='SUCCESS')",Map.of("userId",userId)).getSingleResult();
    }

    public BigDecimal refundedAmount(Instant from,Instant until) {
        // The schema stores refund status but not the refunded portion for partial refunds.
        var sql=new StringBuilder("select coalesce(sum(p.amount),0) from payments p where p.payment_status='REFUNDED'");
        var params=new LinkedHashMap<String,Object>();range(sql,params,"p.updated_at",from,until);
        return (BigDecimal)query(sql.toString(),params).getSingleResult();
    }

    public List<Object[]> dailyRevenue(Instant from, Instant until) {
        var sql = new StringBuilder("select date(convert_tz(paid.paid_at,'+00:00','+05:30')) as period, coalesce(sum(o.total_amount),0), count(o.order_id) from orders o join (select order_id,max(updated_at) paid_at from payments where payment_status='SUCCESS' and order_id is not null group by order_id) paid on paid.order_id=o.order_id where o.order_status<>'CANCELLED'");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"paid.paid_at",from,until);
        sql.append(" group by period order by period"); return rows(sql.toString(),params);
    }

    public List<Object[]> monthlyRevenue(Instant from, Instant until) {
        var sql = new StringBuilder("select date_format(convert_tz(paid.paid_at,'+00:00','+05:30'),'%Y-%m') as period, coalesce(sum(o.total_amount),0), count(o.order_id) from orders o join (select order_id,max(updated_at) paid_at from payments where payment_status='SUCCESS' and order_id is not null group by order_id) paid on paid.order_id=o.order_id where o.order_status<>'CANCELLED'");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"paid.paid_at",from,until);
        sql.append(" group by period order by period"); return rows(sql.toString(),params);
    }

    public List<Object[]> sales(Instant from, Instant until, String query, String paymentStatus,
                                String orderStatus, int offset, int size) {
        var sql = salesSql(false,from,until,query,paymentStatus,orderStatus);
        return rows(sql.sql,sql.params,offset,size);
    }

    public long salesCount(Instant from, Instant until, String query, String paymentStatus, String orderStatus) {
        var sql = salesSql(true,from,until,query,paymentStatus,orderStatus);
        return ((Number)query(sql.sql,sql.params).getSingleResult()).longValue();
    }

    public List<Object[]> topProducts(Instant from, Instant until, boolean ascending, int limit) {
        var params = new LinkedHashMap<String,Object>();
        String condition="paid.order_id is not null and o.order_status<>'CANCELLED'";
        if(from!=null){condition+=" and paid.paid_at>=:from";params.put("from",from);}if(until!=null){condition+=" and paid.paid_at<:until";params.put("until",until);}
        var sql = new StringBuilder("select pr.product_id,pr.product_name,pr.sku,coalesce(sum(case when "+condition+" then oi.quantity else 0 end),0),coalesce(sum(case when "+condition+" then oi.total_price else 0 end),0) from products pr left join order_items oi on oi.product_id=pr.product_id left join orders o on o.order_id=oi.order_id left join (select order_id,max(updated_at) paid_at from payments where payment_status='SUCCESS' and order_id is not null group by order_id) paid on paid.order_id=o.order_id group by pr.product_id,pr.product_name,pr.sku order by sum(case when "+condition+" then oi.quantity else 0 end) ").append(ascending?"asc":"desc").append(",pr.product_name asc limit :limit");
        params.put("limit",limit); return rows(sql.toString(),params);
    }

    public List<Object[]> salesByCategory(Instant from, Instant until, int limit) {
        var sql = new StringBuilder("select c.category_id,c.category_name,sum(oi.quantity),sum(oi.total_price) from order_items oi join products pr on pr.product_id=oi.product_id join categories c on c.category_id=pr.category_id join orders o on o.order_id=oi.order_id join (select order_id,max(updated_at) paid_at from payments where payment_status='SUCCESS' and order_id is not null group by order_id) paid on paid.order_id=o.order_id where o.order_status<>'CANCELLED'");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"paid.paid_at",from,until);
        sql.append(" group by c.category_id,c.category_name order by sum(oi.total_price) desc,c.category_name asc limit :limit");
        params.put("limit",limit); return rows(sql.toString(),params);
    }

    public List<Object[]> topCustomers(Instant from, Instant until, int limit) {
        var sql = new StringBuilder("select u.user_id,u.username,count(o.order_id),sum(o.total_amount) from users u join orders o on o.user_id=u.user_id join (select order_id,max(updated_at) paid_at from payments where payment_status='SUCCESS' and order_id is not null group by order_id) paid on paid.order_id=o.order_id where u.role='CUSTOMER' and o.order_status<>'CANCELLED'");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"paid.paid_at",from,until);
        sql.append(" group by u.user_id,u.username order by sum(o.total_amount) desc,u.username asc limit :limit");
        params.put("limit",limit); return rows(sql.toString(),params);
    }

    public long repeatCustomers(Instant from, Instant until) {
        var sql = new StringBuilder("select count(*) from (select o.user_id from orders o join payments p on p.order_id=o.order_id where p.payment_status='SUCCESS' and o.order_status<>'CANCELLED'");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"p.updated_at",from,until);
        sql.append(" group by o.user_id having count(distinct o.order_id)>=2) repeat_buyers");
        return ((Number)query(sql.toString(),params).getSingleResult()).longValue();
    }

    public List<Object[]> orderStatusCounts(Instant from, Instant until) {
        var sql = new StringBuilder("select o.order_status,count(*) from orders o where 1=1");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"o.created_at",from,until);
        sql.append(" group by o.order_status order by o.order_status"); return rows(sql.toString(),params);
    }

    public List<Object[]> customerGrowth(Instant from, Instant until) {
        var sql = new StringBuilder("select date(convert_tz(u.created_at,'+00:00','+05:30')),count(*) from users u where u.role='CUSTOMER'");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"u.created_at",from,until);
        sql.append(" group by date(convert_tz(u.created_at,'+00:00','+05:30')) order by 1"); return rows(sql.toString(),params);
    }

    public List<Object[]> salesReport(Instant from, Instant until) {
        var sql = new StringBuilder("select p.payment_id,coalesce(o.order_id,0),p.updated_at,p.amount,p.currency,p.payment_method,p.payment_status,coalesce(o.order_status,'NOT_PLACED') from payments p left join orders o on o.order_id=p.order_id where 1=1");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"p.updated_at",from,until);
        sql.append(" order by p.updated_at desc,p.payment_id desc"); return rows(sql.toString(),params,0,100000);
    }

    public List<Object[]> ordersReport(Instant from, Instant until) {
        var sql = new StringBuilder("select o.order_id,o.created_at,o.total_amount,o.currency,o.order_status,coalesce(p.payment_status,'PENDING'),coalesce((select sum(oi.quantity) from order_items oi where oi.order_id=o.order_id),0) from orders o left join payments p on p.order_id=o.order_id where 1=1");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"o.created_at",from,until);
        sql.append(" order by o.created_at desc,o.order_id desc"); return rows(sql.toString(),params,0,100000);
    }

    public List<Object[]> productsReport() {
        return rows("select pr.product_id,pr.sku,pr.product_name,c.category_name,pr.price,pr.stock,pr.status,pr.updated_at from products pr join categories c on c.category_id=pr.category_id order by pr.product_name",Map.of());
    }

    /** Aggregated only: this export deliberately contains no customer identifiers or contact details. */
    public List<Object[]> customersReport(Instant from, Instant until) {
        var sql = new StringBuilder("select date(convert_tz(u.created_at,'+00:00','+05:30')),u.account_status,count(*) from users u where u.role='CUSTOMER'");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"u.created_at",from,until);
        sql.append(" group by date(convert_tz(u.created_at,'+00:00','+05:30')),u.account_status order by 1,2"); return rows(sql.toString(),params);
    }

    private Sql salesSql(boolean count, Instant from, Instant until, String search, String paymentStatus, String orderStatus) {
        var sql = new StringBuilder(count
                ? "select count(*) from payments p join users u on u.user_id=p.user_id left join orders o on o.order_id=p.order_id where 1=1"
                : "select p.payment_id,o.order_id,u.username,p.updated_at,coalesce(o.total_amount,p.amount),p.payment_method,p.payment_status,coalesce(o.order_status,'NOT_PLACED') from payments p join users u on u.user_id=p.user_id left join orders o on o.order_id=p.order_id where 1=1");
        var params = new LinkedHashMap<String,Object>(); range(sql,params,"p.updated_at",from,until);
        if (search != null && !search.isBlank()) { sql.append(" and (lower(u.username) like :search or lower(u.email) like :search or cast(coalesce(o.order_id,p.payment_id) as char) like :search)"); params.put("search","%"+search.trim().toLowerCase()+"%"); }
        if (paymentStatus != null) { sql.append(" and p.payment_status=:paymentStatus"); params.put("paymentStatus",paymentStatus); }
        if (orderStatus != null) { sql.append(" and o.order_status=:orderStatus"); params.put("orderStatus",orderStatus); }
        if (!count) sql.append(" order by p.updated_at desc,p.payment_id desc");
        return new Sql(sql.toString(),params);
    }

    private void range(StringBuilder sql, Map<String,Object> params, String column, Instant from, Instant until) {
        if (from != null) { sql.append(" and ").append(column).append(" >= :from"); params.put("from",from); }
        if (until != null) { sql.append(" and ").append(column).append(" < :until"); params.put("until",until); }
    }

    private List<Object[]> rows(String sql, Map<String,Object> params) { return query(sql,params).getResultList(); }
    private List<Object[]> rows(String sql, Map<String,Object> params, int offset, int limit) {
        Query q=query(sql,params); q.setFirstResult(offset); q.setMaxResults(limit); return q.getResultList();
    }
    private Query query(String sql, Map<String,Object> params) {
        Query q=entityManager.createNativeQuery(sql); params.forEach(q::setParameter); return q;
    }
    private record Sql(String sql, Map<String,Object> params) {}
}
