package com.deepconnect.ats.department.service;

import org.springframework.stereotype.Service;

import com.deepconnect.ats.department.dto.DepartmentReq;
import com.deepconnect.ats.department.dto.DepartmentRes;
import com.deepconnect.ats.department.dto.DepartmentResBase;
import com.deepconnect.ats.department.model.Department;
import com.deepconnect.ats.department.repo.DepartmentRepository;

import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.dto.AtsPageQuery;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.exception.CustomException;

import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.List;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final DepartmentAccessService departmentAccessService;

    private String save(Department department, DepartmentReq req) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        department.setModifiedByUserId(loggedInUser.getUserId());
        department.setModifiedByUserPublicId(loggedInUser.getPublicId());
        department.setOwnerId(loggedInUser.getUserId());
        department.setOwnerPublicId(loggedInUser.getPublicId());
        department.setOwnerName(loggedInUser.getUsername());
        department.setName(req.getName().trim());
        department.setDescription(req.getDescription());
        return departmentRepository.save(department).getPublicId();
    }

    @Transactional
    public String create(DepartmentReq req) {
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        this.assertUniqueWithinAllForCreation(req.getName());
        Department department = new Department();
        department.setCreatedByUserId(loggedInUser.getUserId());
        department.setCreatedByUserPublicId(loggedInUser.getPublicId());
        department.setTenantId(loggedInUser.getTenantId());
        if (req.getParentId() != null) {
            Department parent = departmentRepository.findActiveForUpdate(req.getParentId(), loggedInUser.getTenantId())
                    .orElseThrow(() -> new CustomException(CustomExceptionType.DEPARTMENT_INVALID_PARENT));
            department.setParentDepartmentId(parent.getId());
            department.setParentDepartmentPublicId(parent.getPublicId());
            department.setParentDepartmentName(parent.getName());
        }
        return this.save(department, req);
    }

    @Transactional
    public String update(DepartmentReq req) {
        if (req.getId() == null) 
            throw new InternalServerException(String.format("Invalid Department Id: User: %s, Department: %s", AuthService.getLoggedInUser().getPublicId(), req.getId()));

        Department department = departmentRepository.findActiveForUpdate(req.getId(), AuthService.getLoggedInTenantId())
                .orElseThrow(() -> new InternalServerException(String.format("Department not found: User: %s, Department: %s", AuthService.getLoggedInUser().getPublicId(), req.getId())));

        this.assertUniqueWithinAllForUpdate(req.getName(), department.getId());
        departmentAccessService.assertWriteAccess(AuthService.getLoggedInUser(), department);
        if (req.getParentId() != null && !Objects.equals(req.getParentId(), department.getParentDepartmentPublicId())) {
            throw new CustomException(CustomExceptionType.DEPARTMENT_INVALID_PARENT);
        }
        String oldName = department.getName();
        String id = this.save(department, req);
        if (!Objects.equals(oldName, department.getName())) {
            List<Department> children = departmentRepository.findByTenantIdAndParentDepartmentIdAndDeactivatedFalse(
                    department.getTenantId(), department.getId());
            children.forEach(child -> child.setParentDepartmentName(department.getName()));
            departmentRepository.saveAll(children);
        }
        return id;
    }

    @Transactional
    public void deactivate(String publicId) {
        Department department = departmentRepository.findActiveForUpdate(publicId, AuthService.getLoggedInTenantId()).orElseThrow(() -> new InternalServerException(String.format("Department not found: User: %s, Department: %s", AuthService.getLoggedInUser().getPublicId(), publicId)));
        LoggedInUserDetails loggedInUser = AuthService.getLoggedInUser();
        departmentAccessService.assertWriteAccess(loggedInUser, department);
        if (departmentRepository.existsByTenantIdAndParentDepartmentIdAndDeactivatedFalse(department.getTenantId(), department.getId())) {
            throw new CustomException(CustomExceptionType.DEPARTMENT_HAS_CHILDREN);
        }
        department.setDeactivated(true);
        department.setModifiedByUserId(loggedInUser.getUserId());
        department.setModifiedByUserPublicId(loggedInUser.getPublicId());
        departmentRepository.save(department);
    }

    @Transactional(readOnly = true)
    public DepartmentRes findByDeactivatedFalseAndPublicId(String publicId) {
        Department department = departmentRepository.findByDeactivatedFalseAndPublicId(publicId).orElseThrow(() -> new InternalServerException("Department not found: " + publicId));
        departmentAccessService.assertReadAccess(AuthService.getLoggedInUser(), department);
        return DepartmentRes.from(department);
    }

    @Transactional(readOnly = true)
    public List<DepartmentRes> findAll(AtsPageQuery query) {
        List<Department> result = departmentRepository.findAllForTenantAdmin(AuthService.getLoggedInTenantId());
        return result.stream().map(DepartmentRes::from).toList();
    }

    /**
     * Get all interview plans for the current department as a list. 
     * Used for selection dropdowns e.g. in job position forms
     * @return
     */
    @Transactional(readOnly = true)
    public List<DepartmentResBase> findAllAsList() {
        List<Department> departments = departmentRepository.findAllForTenantAdmin(AuthService.getLoggedInTenantId());
        return departments.stream().map(DepartmentResBase::from).toList();
    }
    
    private void assertUniqueWithinAllForCreation(String name) {
        if(departmentRepository.existsByDeactivatedFalseAndName(name)) {
            throw new CustomException(CustomExceptionType.DUPLICATE_NAME, "department");
        }
    }

    private void assertUniqueWithinAllForUpdate(String name, Long departmentId) {
        if(departmentRepository.existsByDeactivatedFalseAndNameAndIdNot(name, departmentId)) {
            throw new CustomException(CustomExceptionType.DUPLICATE_NAME, "department");
        }
    }

}
