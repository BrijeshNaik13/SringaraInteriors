package com.shringara.interiors.repository;
import com.shringara.interiors.entity.ReturnRequest;import org.springframework.data.jpa.repository.JpaRepository;import java.util.List;
public interface ReturnRequestRepository extends JpaRepository<ReturnRequest,Long>{List<ReturnRequest> findByUserIdOrderByCreatedAtDesc(Long userId);List<ReturnRequest> findAllByOrderByCreatedAtDesc();List<ReturnRequest> findByOrderItemIdAndStatusIn(Long itemId,List<String> statuses);}
