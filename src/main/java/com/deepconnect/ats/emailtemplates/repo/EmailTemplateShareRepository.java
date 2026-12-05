package com.deepconnect.ats.emailtemplates.repo;

import com.deepconnect.ats.common.repo.BaseRepository;
import com.deepconnect.ats.emailtemplates.model.EmailTemplateShare;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmailTemplateShareRepository extends BaseRepository<EmailTemplateShare, Long> {
    
    List<EmailTemplateShare> findByEmailTemplateIdOrderByIdAsc(Long emailTemplateId);

    @Modifying
    @Query(value = "delete from email_template_share where email_template=?1", nativeQuery = true)
    void deleteByEmailTemplateId(Long emailTemplateId);
}
