package com.deepconnect.ats.tenant.repo;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;

import com.deepconnect.ats.common.repo.OperatableBaseRepository;
import com.deepconnect.ats.tenant.model.Tenant;
import com.deepconnect.ats.tenant.enums.TenantType;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface TenantRepository extends OperatableBaseRepository<Tenant, Long> {

    Boolean existsByDeactivatedFalseAndName(String name);

    Boolean existsByDeactivatedFalseAndNameAndIdNot(String name, Long Id);

    boolean existsByJobBoardPath(String jobBoardPath);

    boolean existsByJobBoardPathAndIdNot(String jobBoardPath, Long id);

    Optional<Tenant> findByJobBoardPathAndDeactivatedFalseAndType(String jobBoardPath, TenantType type);

    Optional<Tenant> findByJobBoardPathAndDeactivatedFalseAndTypeIn(String jobBoardPath, Set<TenantType> type);

    Optional<Tenant> findByDeactivatedFalseAndPublicIdAndType(String publicId, TenantType type);

    Optional<Tenant> findByDeactivatedFalseAndType(TenantType type);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Tenant t WHERE t.deactivated = false AND t.publicId = :publicId")
    Optional<Tenant> findForSmtpUpdateByPublicId(@Param("publicId") String publicId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Tenant t WHERE t.deactivated = false AND t.id = :id")
    Optional<Tenant> findForSmtpUpdateById(@Param("id") Long id);

    @Query("SELECT ip FROM Tenant ip WHERE ip.deactivated = false AND ip.type IN :type")
    Page<Tenant> findAllForTenantAdmin(@Param("type") Set<TenantType> type, Pageable pageable);

    @Query("SELECT ip FROM Tenant ip WHERE ip.deactivated = false AND ip.type IN :type")
    List<Tenant> findAllForTenantAdminAsList(@Param("type") Set<TenantType> type);

    @Query("SELECT ip FROM Tenant ip WHERE ip.deactivated = false AND  ip.type = :type AND ip.ownerId = :loggedInUserId")                                                             
    Page<Tenant> findAllForTenantNonAdmin(@Param("type") TenantType type, @Param("loggedInUserId") Long loggedInUserId, Pageable pageable);
    
    @Query("SELECT ip FROM Tenant ip WHERE ip.deactivated = false AND  ip.type = :type AND ip.ownerId = :loggedInUserId")
    List<Tenant> findAllForTenantNonAdminAsList(@Param("type") TenantType type, @Param("loggedInUserId") Long loggedInUserId);
   
}
