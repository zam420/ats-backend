package com.deepconnect.ats.department.repo;
import java.util.List;
import java.util.Optional;
import java.util.Collection;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.deepconnect.ats.common.repo.OperatableBaseRepository;
import com.deepconnect.ats.department.model.Department;

@Repository
public interface DepartmentRepository extends OperatableBaseRepository<Department, Long> {

    Boolean existsByDeactivatedFalseAndName(String name);

    Boolean existsByDeactivatedFalseAndNameAndIdNot(String name, Long Id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Department d WHERE d.publicId = :publicId AND d.tenantId = :tenantId AND d.deactivated = false")
    Optional<Department> findActiveForUpdate(@Param("publicId") String publicId, @Param("tenantId") Long tenantId);

    boolean existsByTenantIdAndParentDepartmentIdAndDeactivatedFalse(Long tenantId, Long parentDepartmentId);

    List<Department> findByTenantIdAndParentDepartmentIdAndDeactivatedFalse(Long tenantId, Long parentDepartmentId);

    List<Department> findByTenantIdAndIdIn(Long tenantId, Collection<Long> ids);

    @Query("SELECT ip FROM Department ip WHERE ip.deactivated = false AND ip.tenantId = :tenantId")
    List<Department> findAllForTenantAdmin(@Param("tenantId") Long tenantId);
   
}
