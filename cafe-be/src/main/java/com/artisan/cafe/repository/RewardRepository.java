package com.artisan.cafe.repository;

import com.artisan.cafe.model.Reward;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RewardRepository extends JpaRepository<Reward, Long> {

    List<Reward> findAllByIsActiveTrueOrderByPointsCostAscIdAsc();

    List<Reward> findAllByOrderByPointsCostAscIdAsc();
}
