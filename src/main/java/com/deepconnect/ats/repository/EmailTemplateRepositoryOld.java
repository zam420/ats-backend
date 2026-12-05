package com.deepconnect.ats.repository;

import com.deepconnect.ats.model.EmailTemplateOld;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EmailTemplateRepositoryOld extends JpaRepository<EmailTemplateOld, Long>, JpaSpecificationExecutor<EmailTemplateOld> {
    List<EmailTemplateOld> findByStatus(Integer status);
    List<EmailTemplateOld> findByCreateById(Long createById);
}
