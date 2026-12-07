package com.shringara.interiors.repository;
import com.shringara.interiors.entity.DeliveryHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface DeliveryHistoryRepository extends JpaRepository<DeliveryHistory,Long>{ List<DeliveryHistory> findByOrderIdOrderByCreatedAtAsc(Long orderId); }
