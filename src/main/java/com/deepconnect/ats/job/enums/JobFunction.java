package com.deepconnect.ats.job.enums;

import com.deepconnect.ats.common.enums.LocalizedBaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

@Getter
public enum JobFunction implements LocalizedBaseEnum {
    ACCOUNTING(0, "accounting"),
    ADMINISTRATION(1, "administration"),
    ADVERTISING(2, "advertising"),
    ANALYSIS(3, "analysis"),
    ARCHITECTURE(4, "architecture"),
    ART_AND_DESIGN(5, "artAndDesign"),
    AUDIT(6, "audit"),
    BUSINESS_DEVELOPMENT(7, "businessDevelopment"),
    CONSULTING(8, "consulting"),
    CUSTOMER_SERVICE(9, "customerService"),
    DATA_AND_ANALYTICS(10, "dataAndAnalytics"),
    EDUCATION_AND_TRAINING(11, "educationAndTraining"),
    ENGINEERING(12, "engineering"),
    FINANCE(13, "finance"),
    HUMAN_RESOURCES(14, "humanResources"),
    INFORMATION_TECHNOLOGY(15, "informationTechnology"),
    LEGAL(16, "legal"),
    LOGISTICS_AND_SUPPLY_CHAIN(17, "logisticsAndSupplyChain"),
    MANAGEMENT(18, "management"),
    MARKETING(19, "marketing"),
    OPERATIONS(20, "operations"),
    PRODUCT_MANAGEMENT(21, "productManagement"),
    PROJECT_MANAGEMENT(22, "projectManagement"),
    PUBLIC_RELATIONS(23, "publicRelations"),
    PURCHASING_AND_PROCUREMENT(24, "purchasingAndProcurement"),
    QUALITY_ASSURANCE(25, "qualityAssurance"),
    RESEARCH_AND_DEVELOPMENT(26, "researchAndDevelopment"),
    RISK_AND_COMPLIANCE(27, "riskAndCompliance"),
    SALES(28, "sales"),
    SECURITY(29, "security"),
    SOCIAL_MEDIA(30, "socialMedia"),
    STRATEGY(31, "strategy"),
    TECHNICAL_SUPPORT(32, "technicalSupport"),
    TRANSLATION_AND_LOCALIZATION(33, "translationAndLocalization"),
    OTHER(34, "other");

    @JsonValue
    private final Integer id;
    private final String key;

    JobFunction(Integer id, String key) {
        this.id = id;
        this.key = "enums.jobFunction." + key;
    }
}
