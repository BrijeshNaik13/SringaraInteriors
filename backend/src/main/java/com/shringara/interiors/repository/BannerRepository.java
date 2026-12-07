package com.shringara.interiors.repository;
import com.shringara.interiors.entity.Banner;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
public interface BannerRepository extends JpaRepository<Banner,Long> {
    List<Banner> findAllByOrderByDisplayOrderAsc();
    @Query("select b from Banner b where b.active=true and (b.startsAt is null or b.startsAt<=:now) and (b.endsAt is null or b.endsAt>=:now) order by b.displayOrder")
    List<Banner> findPublicActive(@Param("now") Instant now);
}
