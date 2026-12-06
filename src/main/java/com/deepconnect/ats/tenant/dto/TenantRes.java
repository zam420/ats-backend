package com.deepconnect.ats.tenant.dto;

import lombok.Setter;
import lombok.Getter;

import java.util.List;

import com.deepconnect.ats.tenant.model.Tenant;

@Getter 
@Setter
public class TenantRes extends TenantResBase {

    private String description;
    private boolean hasLogo;
    private String ownerId;

    private TenantRes(Tenant entity) {
        super(entity);
    }
    
    public static TenantRes from(Tenant entity) {
        TenantRes res = new TenantRes(entity);
        res.setDescription(entity.getDescription());
        res.setHasLogo(entity.getJobPostingLogoPath() != null);
        res.setOwnerId(entity.getOwnerPublicId());
        return res;
    }

    public static List<TenantRes> fromList(List<Tenant> entities) {
        return entities.stream().map(TenantRes::from).toList();
    }

}
