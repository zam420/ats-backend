package com.deepconnect.ats.emailtemplates.repo;

import com.deepconnect.ats.emailtemplates.model.EmailTemplate;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;
import com.deepconnect.ats.common.repo.OperatableBaseWithTenantRepository;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;

@Repository
public interface EmailTemplateRepository extends OperatableBaseWithTenantRepository<EmailTemplate, Long> {

    @Query(value = "SELECT id FROM email_template_default_lock WHERE id = 1 FOR UPDATE", nativeQuery = true)
    Optional<Integer> lockTemplateDefaults();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM EmailTemplate t WHERE t.deactivated = false AND t.isPublicForAll = true"
            + " AND t.isDefaultSystemTemplate = true AND t.emailTemplateType = :type")
    Optional<EmailTemplate> findSystemDefaultForUpdate(@Param("type") EmailTemplateType type);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM EmailTemplate t WHERE t.deactivated = false AND t.isPublicForAll = false"
            + " AND t.isDefaultBrandTemplate = true AND t.tenantId = :tenantId AND t.emailTemplateType = :type")
    Optional<EmailTemplate> findBrandDefaultForUpdate(@Param("tenantId") Long tenantId, @Param("type") EmailTemplateType type);

    @Query("SELECT t FROM EmailTemplate t WHERE t.deactivated = false AND t.isPublicForAll = true"
            + " AND t.isDefaultSystemTemplate = true AND t.emailTemplateType = :type")
    Optional<EmailTemplate> findSystemDefault(@Param("type") EmailTemplateType type);

    @Query("SELECT t FROM EmailTemplate t WHERE t.deactivated = false AND t.isPublicForAll = false"
            + " AND t.isDefaultBrandTemplate = true AND t.tenantId = :tenantId AND t.emailTemplateType = :type")
    Optional<EmailTemplate> findBrandDefault(@Param("tenantId") Long tenantId, @Param("type") EmailTemplateType type);

    Boolean existsByDeactivatedFalseAndName(String name);

    Boolean existsByDeactivatedFalseAndNameAndIdNot(String name, Long Id);

    Boolean existsByDeactivatedFalseAndTenantIdAndName(Long tenantId, String name);

    Boolean existsByDeactivatedFalseAndTenantIdAndNameAndIdNot(Long tenantId, String name, Long Id);

    @Query("SELECT ip FROM EmailTemplate ip WHERE ip.deactivated = false AND ip.tenantId = :tenantId"
            + " AND ip.ownerId = :ownerId AND (ip.emailTemplateType IS NULL OR ip.emailTemplateType IN :visibleTypes)")
    Page<EmailTemplate> findByDeactivatedFalseAndTenantIdAndOwnerId(@Param("tenantId") Long tenantId,
            @Param("ownerId") Long ownerId, @Param("visibleTypes") List<EmailTemplateType> visibleTypes, Pageable pageable);

    @Query("SELECT ip FROM EmailTemplate ip WHERE ip.deactivated = false AND ip.isPublicForAll = true"
            + " AND (ip.emailTemplateType IS NULL OR ip.emailTemplateType IN :visibleTypes)")
    Page<EmailTemplate> findByDeactivatedFalseAndIsPublicForAllTrue(@Param("visibleTypes") List<EmailTemplateType> visibleTypes, Pageable pageable);

    // Page<EvaluationPlan> findByDeactivatedFalseAndIsPublicForTenantTrueAndTenantId(Long tenantId, Pageable pageable);

    // Tenant-public plans, plus the tenant's plans that are shared with at least one specific user
    @Query("SELECT ip FROM EmailTemplate ip WHERE ip.deactivated = false AND ip.tenantId = :tenantId"
     + " AND (ip.isPublicForTenant = true"//records that are shared with everyone within tenant
     + " OR (ip.ownerId = :loggedInUserId AND ip.isSharedWithinTenant = true)"//records that are shared by logged in user within given tenant
     + " OR EXISTS (SELECT 1 FROM EmailTemplateShare s WHERE s.emailTemplateId = ip.id AND s.userId = :loggedInUserId))"//records that are shared with logged in user within given tenant
     + " AND (ip.emailTemplateType IS NULL OR ip.emailTemplateType IN :visibleTypes)")
    Page<EmailTemplate> findPublicOrSharedForTenant(@Param("tenantId") Long tenantId, @Param("loggedInUserId") Long loggedInUserId,
            @Param("visibleTypes") List<EmailTemplateType> visibleTypes, Pageable pageable);

    @Query("SELECT ip FROM EmailTemplate ip WHERE ip.deactivated = false AND (ip.tenantId = :tenantId OR ip.isPublicForAll = true)")
    Page<EmailTemplate> findAllForTenantAdmin(@Param("tenantId") Long tenantId, Pageable pageable);

    @Query("SELECT ip FROM EmailTemplate ip WHERE ip.deactivated = false AND (ip.tenantId = :tenantId OR ip.isPublicForAll = true)")
    List<EmailTemplate> findAllForTenantAdminAsList(@Param("tenantId") Long tenantId);

    @Query("SELECT ip FROM EmailTemplate ip WHERE ip.deactivated = false"
     + " AND ((ip.tenantId = :tenantId AND ip.ownerId = :loggedInUserId)"                                  //owner within tenant
     + " OR (ip.tenantId = :tenantId AND ip.isPublicForTenant = true)"                              //tenant-public plans
     + " OR (ip.tenantId = :tenantId AND EXISTS (SELECT 1 FROM EmailTemplateShare s WHERE s.emailTemplateId = ip.id AND s.userId = :loggedInUserId))" //shared with user
     + " OR ip.isPublicForAll = true)"                                                             //system templates
     + " AND (ip.emailTemplateType IS NULL OR ip.emailTemplateType IN :visibleTypes)")
    Page<EmailTemplate> findAllForTenantNonAdmin(@Param("tenantId") Long tenantId, @Param("loggedInUserId") Long loggedInUserId,
            @Param("visibleTypes") List<EmailTemplateType> visibleTypes, Pageable pageable);
    
    @Query("SELECT ip FROM EmailTemplate ip WHERE ip.deactivated = false"
     + " AND ((ip.tenantId = :tenantId AND ip.ownerId = :loggedInUserId)"                                  //owner within tenant
     + " OR (ip.tenantId = :tenantId AND ip.isPublicForTenant = true)"                              //tenant-public plans
     + " OR (ip.tenantId = :tenantId AND EXISTS (SELECT 1 FROM EmailTemplateShare s WHERE s.emailTemplateId = ip.id AND s.userId = :loggedInUserId))" //shared with user
     + " OR ip.isPublicForAll = true)"
     + " AND (ip.emailTemplateType IS NULL OR ip.emailTemplateType IN :visibleTypes)")
    List<EmailTemplate> findAllForTenantNonAdminAsList(@Param("tenantId") Long tenantId, @Param("loggedInUserId") Long loggedInUserId,
            @Param("visibleTypes") List<EmailTemplateType> visibleTypes);
    

    // @Query("SELECT * FROM EvaluationPlan WHERE deactivated = false AND (tenantId = :tenantId OR isPublicForAll = true)")
    // Page<EvaluationPlan> findAllForTenantAdmin(@Param("tenantId") Long tenantId, Pageable pageable);

    // @Query("SELECT * FROM EvaluationPlan WHERE deactivated = false"
    //  + " AND ((tenantId = :tenantId AND ownerId = :ownerId) OR ((tenantId = :tenantId OR isPublicForTenant = true) OR isPublicForAll = true)")
    // Page<EvaluationPlan> findAllForTenantNonAdmin(@Param("tenantId") Long tenantId, @Param("ownerId") Long ownerId, Pageable pageable);
    
}
