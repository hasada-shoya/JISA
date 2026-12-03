package com.nttdata.eats.orderinfo.order.repository;

import com.nttdata.eats.orderinfo.order.entity.UserEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** users テーブル参照リポジトリ（店舗担当者・配達員メールアドレス参照用）。 */
public interface UserRepository extends JpaRepository<UserEntity, String> {

    /** 店舗ID・ロールに紐づく担当者を1件取得する（BR-002: 1店舗1担当者）。 */
    Optional<UserEntity> findFirstByStoreIdAndRole(String storeId, String role);

    /**
     * ログイン時に取得した Cognito email クレームを users.email へ反映する。
     * 値が変化する場合のみ更新する。
     */
    @Modifying
    @Query("UPDATE UserEntity u SET u.email = :email, u.updatedAt = CURRENT_TIMESTAMP "
            + "WHERE u.userId = :userId AND (u.email IS NULL OR u.email <> :email)")
    int updateEmailIfChanged(@Param("userId") String userId, @Param("email") String email);
}
