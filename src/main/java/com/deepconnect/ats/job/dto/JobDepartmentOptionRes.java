package com.deepconnect.ats.job.dto;

import com.deepconnect.ats.department.model.Department;

public record JobDepartmentOptionRes(String id, String name, String parent, String parentId) {
    public static JobDepartmentOptionRes from(Department department) {
        return new JobDepartmentOptionRes(department.getPublicId(), department.getName(),
                department.getParentDepartmentName(), department.getParentDepartmentPublicId());
    }
}
