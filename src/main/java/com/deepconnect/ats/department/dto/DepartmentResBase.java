package com.deepconnect.ats.department.dto;

import lombok.Data;

import java.util.List;

import com.deepconnect.ats.department.model.Department;

@Data
public class DepartmentResBase {

    private String id;
    private String name;

    protected DepartmentResBase(Department entity) {
        this.id = entity.getPublicId();
        this.name = entity.getName();
    }
    
    public static DepartmentResBase from(Department entity) {
        return new DepartmentResBase(entity);
    }

    public static List<DepartmentResBase> from(List<Department> entities) {
        return entities.stream().map(DepartmentResBase::from).toList();
    }

}
