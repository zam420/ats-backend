package com.deepconnect.ats.emailtemplates.service;

import com.deepconnect.ats.auth.service.AuthService;
import com.deepconnect.ats.common.exception.InternalServerException;
import com.deepconnect.ats.dto.AtsPageQuery;
import com.deepconnect.ats.dto.AtsPageRsp;
import com.deepconnect.ats.model.EmailTemplateOld;
import com.deepconnect.ats.model.EmailTemplateSharing;
import com.deepconnect.ats.repository.EmailTemplateRepositoryOld;
import com.deepconnect.ats.repository.EmailTemplateSharingRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailTemplateServiceOld {

    private final EmailTemplateRepositoryOld emailTemplateRepository;
    private final EmailTemplateSharingRepository sharingRepository;

    public AtsPageRsp<EmailTemplateOld> listTemplates(AtsPageQuery query) {
        Page<EmailTemplateOld> page = emailTemplateRepository.findAll(query.toPageable());
        return AtsPageRsp.of(page);
    }

    public List<EmailTemplateOld> listActive() {
        return emailTemplateRepository.findByStatus(0);
    }

    public Optional<EmailTemplateOld> getById(Long id) {
        return emailTemplateRepository.findById(id);
    }

    @Transactional
    public Long save(EmailTemplateOld template) {
        Long currentUserId = AuthService.getLoggedInUserId();
        if (currentUserId == null) currentUserId = 1L;

        EmailTemplateOld entity;
        if (template.getId() != null) {
            entity = emailTemplateRepository.findById(template.getId())
                    .orElseThrow(() -> new InternalServerException("Email template not found: " + template.getId()));
            entity.setLastModifiedById(currentUserId);
        } else {
            entity = new EmailTemplateOld();
            entity.setCreateById(currentUserId);
            entity.setLastModifiedById(currentUserId);
        }

        if (template.getName() != null) entity.setName(template.getName());
        if (template.getSubject() != null) entity.setSubject(template.getSubject());
        if (template.getContent() != null) entity.setContent(template.getContent());
        if (template.getRecruitmentType() != null) entity.setRecruitmentType(template.getRecruitmentType());
        if (template.getWorkLocation() != null) entity.setWorkLocation(template.getWorkLocation());
        if (template.getNotes() != null) entity.setNotes(template.getNotes());
        if (template.getStatus() != null) entity.setStatus(template.getStatus());
        else if (entity.getStatus() == null) entity.setStatus(0);
        if (template.getFields() != null) entity.setFields(template.getFields());

        return emailTemplateRepository.save(entity).getId();
    }

    @Transactional
    public void changeStatus(Long id, Integer status) {
        EmailTemplateOld template = emailTemplateRepository.findById(id)
                .orElseThrow(() -> new InternalServerException("Email template not found: " + id));
        template.setStatus(status);
        emailTemplateRepository.save(template);
    }

    @Transactional
    public void saveSharing(Long templateId, List<Long> toUserIds) {
        Long currentUserId = AuthService.getLoggedInUserId();
        if (currentUserId == null) currentUserId = 1L;

        if (toUserIds == null) return;
        for (Long toUserId : toUserIds) {
            sharingRepository.save(EmailTemplateSharing.builder()
                    .templateId(templateId)
                    .shareFromId(currentUserId)
                    .shareToId(toUserId)
                    .status(0)
                    .build());
        }
    }
}
