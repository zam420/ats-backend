package com.deepconnect.ats.department.service;

import org.springframework.util.CollectionUtils;
import java.util.Objects;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.department.model.Department;
import com.deepconnect.ats.rbac.enums.PermissionType;
import com.deepconnect.ats.common.enums.AccessType;

@Slf4j
@Service
@RequiredArgsConstructor
public class DepartmentAccessService {
    
    /**
     * Determines the access type of a user for a given evaluation department.
     * For users with appropriate permissions, this method will return the appropriate access type based on ownership, tenant-level access, and public visibility.
     * This is to ensure that the users with the same appropriate permissions can't access each other's data.
     * @param user the user whose access is being determined
     * @param department the evaluation department for which access is being checked
     * @return the access type of the user for the given evaluation department
     */
    public AccessType getAccessType(LoggedInUserDetails user, Department department) {
        if(user.getTenantId() != null && Objects.equals(user.getTenantId(), department.getTenantId())){
            if(user.hasPermission(PermissionType.DEPARTMENT_ADMIN))
                return AccessType.TENANT_ADMIN;
            else if(user.hasPermission(PermissionType.DEPARTMENT_SEARCH))
                return AccessType.READ;
        }
            
        return AccessType.NONE;
    }

    public void assertWriteAccess(LoggedInUserDetails loggedInUser, Department department) {
        AccessType accessType = this.getAccessType(loggedInUser, department);
        if(accessType != AccessType.SYSTEM_ADMIN && accessType != AccessType.TENANT_ADMIN && accessType != AccessType.WRITE) {
            throw new InternalServerException("Not sufficient access to modify the evaluation department: " + loggedInUser.getPublicId());
        }
    }

    public void assertReadAccess(LoggedInUserDetails loggedInUser, Department department) {
        AccessType accessType = this.getAccessType(loggedInUser, department);
        if(accessType != AccessType.SYSTEM_ADMIN && accessType != AccessType.TENANT_ADMIN && accessType != AccessType.WRITE && accessType != AccessType.READ) {
            throw new InternalServerException("Not sufficient access to view the evaluation department: " + loggedInUser.getPublicId());
        }
    }

}
