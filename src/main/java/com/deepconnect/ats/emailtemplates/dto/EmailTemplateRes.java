package com.deepconnect.ats.emailtemplates.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

import com.deepconnect.ats.emailtemplates.model.EmailTemplate;
import com.deepconnect.ats.emailtemplates.enums.EmailTemplateType;

@Getter
@Setter 
public class EmailTemplateRes extends EmailTemplateResBase {
    
    private String subject;
    
    private String content;

    private String fromEmailAddress;
    private EmailTemplateType emailTemplateType;
    private String emailTemplateTypeName;

    protected EmailTemplateRes(EmailTemplate entity) {
        super(entity);
        this.subject = entity.getSubject();
        this.content = entity.getContent();
        this.fromEmailAddress = entity.getFromEmailAddress();
        this.emailTemplateType = entity.getEmailTemplateType();
    }
    
    public static EmailTemplateRes from(EmailTemplate entity) {
        return new EmailTemplateRes(entity);
    }

    public static List<EmailTemplateRes> fromList(List<EmailTemplate> entities) {
        return entities.stream().map(EmailTemplateRes::from).toList();
    }
}
