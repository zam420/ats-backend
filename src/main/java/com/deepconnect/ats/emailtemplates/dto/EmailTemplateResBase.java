package com.deepconnect.ats.emailtemplates.dto;

import lombok.Data;

import com.deepconnect.ats.emailtemplates.model.EmailTemplate;

@Data
public class EmailTemplateResBase {

    protected String id;
    protected String name;
    protected String description;
    protected Boolean isPublic;
    protected Boolean isSystemTemplate;
    protected Boolean isDefaultSystemTemplate;
    protected Boolean isDefaultBrandTemplate;
    protected Boolean isSharedWithinTenant;
    protected String ownerId;
    protected String ownerName; 

    protected EmailTemplateResBase(EmailTemplate entity) {
        this.id = entity.getPublicId();
        this.name = entity.getName();
        this.description = entity.getDescription();
        this.isPublic = entity.getIsPublicForTenant();
        this.isSystemTemplate = entity.getIsPublicForAll();
        this.isDefaultSystemTemplate = entity.getIsDefaultSystemTemplate();
        this.isDefaultBrandTemplate = entity.getIsDefaultBrandTemplate();
        this.isSharedWithinTenant = entity.getIsSharedWithinTenant();
        this.ownerId = entity.getOwnerPublicId();
        this.ownerName = entity.getOwnerName();
    }
    
    public static EmailTemplateResBase from(EmailTemplate entity) {
        return new EmailTemplateResBase(entity);
    }

}
