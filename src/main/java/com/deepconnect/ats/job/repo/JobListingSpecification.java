package com.deepconnect.ats.job.repo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

import org.springframework.data.jpa.domain.Specification;

import com.deepconnect.ats.common.enums.LocalizedBaseEnum;
import com.deepconnect.ats.job.dto.JobPositionSearchQuery;
import com.deepconnect.ats.job.enums.JobEmploymentType;
import com.deepconnect.ats.job.enums.JobExperienceLevelType;
import com.deepconnect.ats.job.enums.JobFunction;
import com.deepconnect.ats.job.enums.JobStatus;
import com.deepconnect.ats.job.enums.JobWorkArrangementType;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.deepconnect.ats.user.model.User;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

public final class JobListingSpecification {
    private static final Set<String> SORT_FIELDS = Set.of("title", "application_count", "employment_type_name",
            "work_arrangement_type_name", "experience_level_type_name", "job_function_name", "status", "published_at", "owner_name");

    private JobListingSpecification() {}

    public static Specification<JobPosition> create(JobPositionSearchQuery search,
            Function<LocalizedBaseEnum, String> localize) {
        String sort = search.getOrderBy();
        if (sort != null && !sort.isBlank() && !SORT_FIELDS.contains(sort)) {
            throw new IllegalArgumentException("Invalid job sort field");
        }
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            Expression<String> ownerName = null;
            if ((search.getOwnerName() != null && !search.getOwnerName().isBlank()) || "owner_name".equals(sort)) {
                Join<JobPosition, User> owner = root.join("owner", JoinType.LEFT);
                ownerName = cb.trim(cb.concat(cb.concat(cb.coalesce(owner.get("firstName"), ""), " "),
                        cb.coalesce(owner.get("lastName"), "")));
            }
            if (search.getOwnerName() != null && !search.getOwnerName().isBlank()) {
                String text = search.getOwnerName().trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\")
                        .replace("%", "\\%").replace("_", "\\_");
                predicates.add(cb.like(cb.lower(ownerName), "%" + text + "%", '\\'));
            }
            if (search.getApplicationCount() != null) {
                predicates.add(cb.equal(applicationCount(root, query, cb), search.getApplicationCount()));
            }
            if (sort != null && !sort.isBlank() && query.getResultType() != Long.class) {
                Expression<?> sortValue = switch (sort) {
                    case "title" -> cb.lower(root.get("title"));
                    case "application_count" -> applicationCount(root, query, cb);
                    case "employment_type_name" -> localized(root.get("employmentType"), cb, JobEmploymentType.values(), localize);
                    case "work_arrangement_type_name" -> localized(root.get("workArrangementType"), cb, JobWorkArrangementType.values(), localize);
                    case "experience_level_type_name" -> localized(root.get("experienceLevelType"), cb, JobExperienceLevelType.values(), localize);
                    case "job_function_name" -> localized(root.get("jobFunction"), cb, JobFunction.values(), localize);
                    case "status" -> localized(root.get("status"), cb, JobStatus.values(), localize);
                    case "published_at" -> root.get("publishedAt");
                    case "owner_name" -> cb.lower(ownerName);
                    default -> throw new IllegalStateException("Validated sort field was not handled");
                };
                List<jakarta.persistence.criteria.Order> order = new ArrayList<>();
                if ("published_at".equals(sort)) {
                    order.add(cb.asc(cb.selectCase().when(cb.isNull(sortValue), 1).otherwise(0)));
                }
                order.add(Boolean.TRUE.equals(search.getIsAsc()) ? cb.asc(sortValue) : cb.desc(sortValue));
                order.add(cb.asc(root.get("id")));
                query.orderBy(order);
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Expression<Long> applicationCount(Root<JobPosition> position, CriteriaQuery<?> query,
            CriteriaBuilder cb) {
        Subquery<Long> count = query.subquery(Long.class);
        Root<JobApplication> application = count.from(JobApplication.class);
        count.select(cb.count(application)).where(cb.equal(application.get("jobPositionId"), position.get("id")));
        return count;
    }

    private static <T extends Enum<T> & LocalizedBaseEnum> Expression<String> localized(Expression<T> value,
            CriteriaBuilder cb, T[] values, Function<LocalizedBaseEnum, String> localize) {
        CriteriaBuilder.SimpleCase<T, String> labels = cb.selectCase(value);
        for (T option : values) labels.when(option, localize.apply(option));
        return cb.lower(labels.otherwise(""));
    }
}
