package com.deepconnect.ats.job.dto;

import com.deepconnect.ats.department.model.Department;
import lombok.Data;

@Data
public class JobDepartmentOptionRes {
    private String id;
    private String name;
    private String parent;
    private String parentId;

    public static JobDepartmentOptionRes from(Department department) {
        JobDepartmentOptionRes res = new JobDepartmentOptionRes();
        res.setId(department.getPublicId());
        res.setName(department.getName());
        res.setParent(department.getParentDepartmentName());
        res.setParentId(department.getParentDepartmentPublicId());
        return res;
    }
}
