package com.deepconnect.ats.user.repo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.deepconnect.ats.rbac.enums.RoleType;
import com.deepconnect.ats.rbac.model.UserRole;
import com.deepconnect.ats.user.dto.UserSearchQuery;
import com.deepconnect.ats.user.model.User;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

public final class UserManagementSpecification {
    private static final Set<String> SORT_FIELDS = Set.of("name", "email", "role", "user_status", "join_date");
    private static final Set<String> STATUSES = Set.of("active", "inactive", "invitation_pending", "locked");
    private static final Set<String> ROLES = Set.of("sa", "hra", "rec", "hm", "itv", "cdt");

    private UserManagementSpecification() {}

    public static Specification<User> create(Long tenantId, Boolean deactivated, boolean lockedOnly,
            boolean isSystemAdmin, UserSearchQuery filters) {
        String sort = filters.getOrderBy();
        if (sort != null && !sort.isBlank() && !SORT_FIELDS.contains(sort)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid user sort field");
        }
        if (filters.getUserStatus() != null && !filters.getUserStatus().isBlank()
                && !STATUSES.contains(filters.getUserStatus())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid user status filter");
        }
        if (filters.getRole() != null && !filters.getRole().isBlank() && !ROLES.contains(filters.getRole())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid role filter");
        }
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            if (deactivated != null) {
                predicates.add(cb.equal(root.get("deactivated"), deactivated));
            }
            if (lockedOnly) {
                predicates.add(cb.isTrue(root.get("locked")));
            }
            if (!isSystemAdmin) {
                predicates.add(cb.not(roleExists(root, query.subquery(Long.class), cb, RoleType.SYSTEM_ADMIN.getRoleCode())));
            }
            Expression<String> name = cb.trim(cb.concat(
                    cb.concat(cb.coalesce(root.get("firstName"), ""), " "),
                    cb.coalesce(root.get("lastName"), "")));
            addContains(predicates, cb, name, filters.getName());
            addContains(predicates, cb, root.get("email"), filters.getEmail());
            if (filters.getRole() != null && !filters.getRole().isBlank()) {
                predicates.add(roleExists(root, query.subquery(Long.class), cb, filters.getRole()));
            }
            Expression<String> status = status(root, cb);
            if (filters.getUserStatus() != null && !filters.getUserStatus().isBlank()) {
                predicates.add(cb.equal(status, filters.getUserStatus()));
            }
            if (filters.getJoinDate() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("joinDate"), filters.getJoinDate().atStartOfDay()));
                predicates.add(cb.lessThan(root.get("joinDate"), filters.getJoinDate().plusDays(1).atStartOfDay()));
            }
            if (sort != null && !sort.isBlank() && query.getResultType() != Long.class) {
                Expression<?> sortValue = switch (sort) {
                    case "name" -> cb.lower(name);
                    case "email" -> cb.lower(root.get("email"));
                    case "role" -> roleName(root, query.subquery(String.class), cb);
                    case "user_status" -> status;
                    case "join_date" -> root.get("joinDate");
                    default -> throw new IllegalStateException("Validated sort field was not handled");
                };
                query.orderBy(Boolean.TRUE.equals(filters.getIsAsc()) ? cb.asc(sortValue) : cb.desc(sortValue),
                        cb.asc(root.get("id")));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static void addContains(List<Predicate> predicates, CriteriaBuilder cb, Expression<String> value, String text) {
        if (text == null || text.isBlank()) return;
        String escaped = text.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_");
        predicates.add(cb.like(cb.lower(value), "%" + escaped + "%", '\\'));
    }

    private static Predicate roleExists(Root<User> user, Subquery<Long> subquery, CriteriaBuilder cb, String role) {
        Root<UserRole> userRole = subquery.from(UserRole.class);
        subquery.select(userRole.get("id")).where(cb.equal(userRole.get("userId"), user.get("id")),
                cb.equal(userRole.get("roleCode"), role));
        return cb.exists(subquery);
    }

    private static Expression<String> status(Root<User> user, CriteriaBuilder cb) {
        return cb.<String>selectCase()
                .when(cb.isTrue(user.get("locked")), "locked")
                .when(cb.isNotNull(user.get("invitationTokenHash")), "invitation_pending")
                .when(cb.isTrue(user.get("deactivated")), "inactive")
                .otherwise("active");
    }

    private static Expression<String> roleName(Root<User> user, Subquery<String> subquery, CriteriaBuilder cb) {
        Root<UserRole> role = subquery.from(UserRole.class);
        Expression<String> label = cb.<String, String>selectCase(role.get("roleCode"))
                .when("sa", "system admin").when("hra", "hr admin").when("rec", "recruiter")
                .when("hm", "hiring manager").when("itv", "interviewer").when("cdt", "candidate")
                .otherwise(role.get("roleCode"));
        subquery.select(cb.least(label)).where(cb.equal(role.get("userId"), user.get("id")));
        return cb.coalesce(subquery, "");
    }
}
