package com.deepconnect.ats.emailtemplates.dto;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.deepconnect.ats.emailtemplates.model.EmailTemplate;
import com.nimbusds.oauth2.sdk.util.CollectionUtils;

@Getter
@Setter 
public class EmailTemplateDetailsRes extends EmailTemplateRes {
    
    private Set<String> sharedWithUserIds;

    protected EmailTemplateDetailsRes(EmailTemplate entity) {
        super(entity);
        if(!CollectionUtils.isEmpty(entity.getSharedWithUsers())){
            setIsPublic(false);
            setIsSharedWithinTenant(true);
        }
        setSharedWithUserIds(
        entity.getSharedWithUsers() == null
            ? Set.of()
            : entity.getSharedWithUsers().stream().map(u -> u.getUser().getPublicId()).collect(Collectors.toSet())
        );
    }

    public static EmailTemplateDetailsRes from(EmailTemplate entity) {
        return new EmailTemplateDetailsRes(entity);
    }

    public static List<EmailTemplateDetailsRes> fromListOfEmailTemplates(List<EmailTemplate> entities) {
        return entities.stream().map(EmailTemplateDetailsRes::from).toList();
    }
}
