package com.deepconnect.ats.tenant.dto;

import lombok.Data;

import java.util.List;

import com.deepconnect.ats.tenant.model.Tenant;

@Data
public class TenantDetailsRes {
    private String id;
    private String name;
    private String description;
    private String jobBoardPath;
    private boolean hasLogo;
    private boolean hasHeaderLogo;
    private boolean hasBanner;
    private String ownerId;
    
    public static TenantDetailsRes from(Tenant entity) {
        TenantDetailsRes res = new TenantDetailsRes();
        res.setId(entity.getPublicId());
        res.setName(entity.getName());
        res.setDescription(entity.getDescription());
        res.setJobBoardPath(entity.getJobBoardPath());
        res.setHasLogo(entity.getJobPostingLogoPath() != null);
        res.setHasHeaderLogo(entity.getHeaderLogoPath() != null);
        res.setHasBanner(entity.getBannerPath() != null);
        res.setOwnerId(entity.getOwnerPublicId());
        return res;
    }

    public static List<TenantDetailsRes> fromList(List<Tenant> entities) {
        return entities.stream().map(TenantDetailsRes::from).toList();
    }
}
