package com.deepconnect.ats.user.repo;

import com.deepconnect.ats.user.model.User;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.deepconnect.ats.common.repo.OperatableBaseRepository;

@Repository
public interface UserRepository extends OperatableBaseRepository<User, Long>, JpaSpecificationExecutor<User> {

    //This is used only internally
    List<User> findByIdIn(Set<Long> ids);

    //This is used only internally when system sends to fail creating a new user for any reason (e.g. failure to send activation/invitation email)
    @Modifying
    @Query(value = "delete from rbac_user where email=?1",nativeQuery = true)
    void deleteUser(String email);

    Page<User> findByTenantIdAndDeactivated(Long tenantId, Boolean deactivated, Pageable pageable);

    Page<User> findByTenantIdAndLockedTrue(Long tenantId, Pageable pageable);

    @Query("SELECT u FROM User u WHERE u.tenantId = :tenantId AND u.locked = true " +
           "AND NOT EXISTS (SELECT ur.id FROM UserRole ur WHERE ur.userId = u.id AND ur.roleCode = :excludedRole)")
    Page<User> findLockedByTenantIdForNonSystemAdmin(@Param("tenantId") Long tenantId,
            @Param("excludedRole") String excludedRole, Pageable pageable);

    @Query("SELECT u FROM User u WHERE u.tenantId = :tenantId " +
           "AND (:deactivated IS NULL OR u.deactivated = :deactivated) " +
           "AND NOT EXISTS (SELECT ur.id FROM UserRole ur WHERE ur.userId = u.id AND ur.roleCode = :excludedRole)")
    Page<User> findByTenantIdForNonSystemAdmin(@Param("tenantId") Long tenantId, @Param("deactivated") Boolean deactivated,
            @Param("excludedRole") String excludedRole, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findByInvitationTokenHash(String invitationTokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.publicId = :publicId")
    Optional<User> findByPublicIdForUpdate(@Param("publicId") String publicId);

    Optional<User> findByPublicIdAndDeactivatedFalseAndLockedFalse(String publicId);
    Set<User> findByPublicIdInAndDeactivatedFalseAndLockedFalse(Set<String> publicIds);

    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);

    List<User> findByTenantIdAndDeactivatedFalseAndLockedFalse(Long tenantId);
    List<User> findByTenantIdAndPublicIdIn(Long tenantId, Set<String> publicIds);

    @Query("SELECT ur.roleCode FROM UserRole ur WHERE ur.userId = :userId")
    List<String> findRoleCodesByUserId(@Param("userId") Long userId);

    @Query("SELECT ur.userId, ur.roleCode FROM UserRole ur WHERE ur.userId IN :userIds")
    List<Object[]> findRoleCodesByUserIdIn(@Param("userIds") Set<Long> userIds);

    @Query("SELECT ur.roleCode FROM UserRole ur WHERE ur.userPublicId = :userPublicId")
    List<String> findRoleCodesByUserPublicId(@Param("userPublicId") String userPublicId);

    @Query("SELECT DISTINCT u FROM User u JOIN UserRole ur ON u.id = ur.userId " +
           "WHERE u.tenantId = :tenantId " +
           "AND u.deactivated = false " +
           "AND u.locked = false " +
           "AND ur.roleCode IN :roleCodes")
    List<User> findActiveUsersByTenantAndRoleCodes(
        @Param("tenantId") Long tenantId, 
        @Param("roleCodes") Set<String> roleCodes
    );
    
}
