package com.nttdata.eats.deliveryselection.selection.repository;

import com.nttdata.eats.deliveryselection.selection.entity.UserEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;

/**
 * users テーブルリポジトリ。
 * REQ-010: role='courier' かつ is_active=true の配達員一覧取得に使用する。
 */
public interface UserRepository extends JpaRepository<UserEntity, String> {

    /** 指定ロールかつ稼働中のユーザーを全件取得する。 */
    List<UserEntity> findByRoleAndIsActiveTrue(String role);

    @Query(value = "SELECT * FROM users "
            + "WHERE user_id = :userId AND role = 'courier' AND is_active = TRUE "
            + "FOR UPDATE SKIP LOCKED", nativeQuery = true)
    Optional<UserEntity> findCourierByUserIdForUpdate(@Param("userId") String userId);
}
