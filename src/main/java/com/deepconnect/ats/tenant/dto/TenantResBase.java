package com.deepconnect.ats.tenant.dto;

import lombok.Data;

import java.util.List;

import com.deepconnect.ats.tenant.model.Tenant;

@Data
public class TenantResBase {

    private String id;
    private String name;

    protected TenantResBase(Tenant entity) {
        this.id = entity.getPublicId();
        this.name = entity.getName();
    }
    
    public static TenantResBase from(Tenant entity) {
        return new TenantResBase(entity);
    }

    public static List<TenantResBase> from(List<Tenant> entities) {
        return entities.stream().map(TenantResBase::from).toList();
    }

}
