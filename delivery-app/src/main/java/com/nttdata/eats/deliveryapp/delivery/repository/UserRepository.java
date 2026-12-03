package com.nttdata.eats.deliveryapp.delivery.repository;

import com.nttdata.eats.deliveryapp.delivery.entity.UserEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<UserEntity, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserEntity u WHERE u.userId = :userId AND u.role = 'courier'")
    Optional<UserEntity> findCourierByUserIdForUpdate(@Param("userId") String userId);
}