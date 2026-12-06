package com.deepconnect.ats.department.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

import com.deepconnect.ats.department.model.Department;

@Getter
@Setter 
public class DepartmentRes extends DepartmentResBase {

    private String description;
    private String parentDepartmentName;
    private String parentDepartmentPublicId;

    private DepartmentRes(Department entity) {
        super(entity);
    }
    
    public static DepartmentRes from(Department entity) {
        DepartmentRes res = new DepartmentRes(entity);
        res.setDescription(entity.getDescription());
        res.setParentDepartmentName(entity.getParentDepartmentName());
        res.setParentDepartmentPublicId(entity.getParentDepartmentPublicId());
        return res;
    }

    public static List<DepartmentRes> fromList(List<Department> entities) {
        return entities.stream().map(DepartmentRes::from).toList();
    }

}
