package com.deepconnect.ats.job.repo;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.util.List;

import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.junit.jupiter.api.Test;

import com.deepconnect.ats.job.dto.JobPositionSearchQuery;
import com.deepconnect.ats.job.enums.JobFunction;
import com.deepconnect.ats.job.model.JobPosition;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;

class JobFunctionSearchTest {
    @Test
    void candidateSearchFiltersSelectedFunctionsAndRejectsInvalidIds() {
        var search = new JobPositionSearchQuery();
        search.setJobFunctions(List.of(JobFunction.ENGINEERING.getId(), JobFunction.SALES.getId()));
        Root<JobPosition> root = mock(Root.class);
        Path<JobFunction> function = mock(Path.class);
        when(root.<JobFunction>get("jobFunction")).thenReturn(function);
        var cb = mock(HibernateCriteriaBuilder.class);
        var query = mock(CriteriaQuery.class);

        JobPositionSearchSpecification.forCandidate(search).toPredicate(root, query, cb);
        verify(function).in(List.of(JobFunction.ENGINEERING, JobFunction.SALES));

        search.setJobFunctions(List.of(999));
        assertThrows(IllegalArgumentException.class,
                () -> JobPositionSearchSpecification.forCandidate(search).toPredicate(root, query, cb));
    }

    @Test
    void tenantJobListFiltersSelectedFunctions() {
        var search = new JobPositionSearchQuery();
        search.setJobFunctions(List.of(JobFunction.ENGINEERING.getId(), JobFunction.SALES.getId()));
        Root<JobPosition> root = mock(Root.class);
        Path<JobFunction> function = mock(Path.class);
        when(root.<JobFunction>get("jobFunction")).thenReturn(function);
        var cb = mock(HibernateCriteriaBuilder.class);
        var query = mock(CriteriaQuery.class);

        JobPositionSearchSpecification.forTenantUser(search, 2L, 3L, "user", true).toPredicate(root, query, cb);

        verify(function).in(List.of(JobFunction.ENGINEERING, JobFunction.SALES));
    }
}
