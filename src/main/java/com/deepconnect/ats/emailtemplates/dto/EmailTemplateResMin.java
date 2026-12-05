package com.deepconnect.ats.emailtemplates.dto;

import lombok.Data;

import java.util.List;

import com.deepconnect.ats.emailtemplates.model.EmailTemplate;


@Data
public class EmailTemplateResMin {
    private String id;
    private String name;
    private Boolean isPublic;
    private Boolean isSystemTemplate;
    
    public static EmailTemplateResMin from(EmailTemplate entity) {
        EmailTemplateResMin res = new EmailTemplateResMin();
        res.setId(entity.getPublicId());
        res.setName(entity.getName());
        res.setIsPublic(entity.getIsPublicForTenant());
        res.setIsSystemTemplate(entity.getIsPublicForAll());
        return res;
    }

    public static EmailTemplateResMin from(EmailTemplateRes entity) {
        EmailTemplateResMin res = new EmailTemplateResMin();
        res.setId(entity.getId());
        res.setName(entity.getName());
        res.setIsPublic(entity.getIsPublic());
        res.setIsSystemTemplate(entity.getIsSystemTemplate());
        return res;
    }

    public static List<EmailTemplateResMin> fromList(List<EmailTemplate> entities) {
        return entities.stream().map(EmailTemplateResMin::from).toList();
    }

    public static List<EmailTemplateResMin> fromResList(List<EmailTemplateRes> entities) {
        return entities.stream().map(EmailTemplateResMin::from).toList();
    }
}
