package com.deepconnect.ats.job.repo;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.deepconnect.ats.job.dto.JobPositionSearchQuery;
import com.deepconnect.ats.job.enums.JobFunction;
import com.deepconnect.ats.job.model.JobPosition;
import com.deepconnect.ats.jobapplication.model.JobApplication;
import com.deepconnect.ats.user.model.User;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import jakarta.persistence.criteria.Order;

class JobListingSpecificationTest {
    @Test
    void filtersByApplicationCountBeforePagination() {
        var search = new JobPositionSearchQuery();
        search.setApplicationCount(0L);
        Root<JobPosition> job = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Subquery<Long> count = mock(Subquery.class);
        Root<JobApplication> application = mock(Root.class);
        Expression<Long> countExpression = mock(Expression.class);
        Predicate relation = mock(Predicate.class);
        when(query.subquery(Long.class)).thenReturn(count);
        when(count.from(JobApplication.class)).thenReturn(application);
        when(cb.count(application)).thenReturn(countExpression);
        when(count.select(countExpression)).thenReturn(count);
        when(cb.equal(application.get("jobPositionId"), job.get("id"))).thenReturn(relation);
        when(count.where(relation)).thenReturn(count);

        JobListingSpecification.create(search, option -> option.getKey()).toPredicate(job, query, cb);

        verify(cb).equal(count, 0L);
        verify(count).where(relation);
    }

    @Test
    void filtersOwnerByTheDisplayedFullName() {
        var search = new JobPositionSearchQuery();
        search.setOwnerName("  Jane_%  ");
        Root<JobPosition> job = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class, RETURNS_DEEP_STUBS);
        Join<JobPosition, User> owner = mock(Join.class);
        Path<String> first = mock(Path.class);
        Path<String> last = mock(Path.class);
        when(job.<JobPosition, User>join("owner", JoinType.LEFT)).thenReturn(owner);
        when(owner.<String>get("firstName")).thenReturn(first);
        when(owner.<String>get("lastName")).thenReturn(last);

        JobListingSpecification.create(search, option -> option.getKey()).toPredicate(job, query, cb);

        verify(cb).like(any(Expression.class), eq("%jane\\_\\%%"), eq('\\'));
        verify(owner).get("firstName");
        verify(owner).get("lastName");
    }

    @Test
    void rejectsUnsupportedSortsIncludingLocation() {
        var search = new JobPositionSearchQuery();
        search.setOrderBy("work_location");
        assertThrows(IllegalArgumentException.class, () -> JobListingSpecification.create(search, option -> option.getKey()));
        search.setOrderBy("password");
        assertThrows(IllegalArgumentException.class, () -> JobListingSpecification.create(search, option -> option.getKey()));
    }

    @Test
    void sortsTitleInRequestedDirectionWithStableTieBreak() {
        var search = new JobPositionSearchQuery();
        search.setOrderBy("title");
        search.setIsAsc(true);
        Root<JobPosition> job = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path<String> title = mock(Path.class);
        Path<Long> id = mock(Path.class);
        Expression<String> loweredTitle = mock(Expression.class);
        Order primary = mock(Order.class);
        Order tieBreak = mock(Order.class);
        doReturn(JobPosition.class).when(query).getResultType();
        when(job.<String>get("title")).thenReturn(title);
        when(job.<Long>get("id")).thenReturn(id);
        when(cb.lower(title)).thenReturn(loweredTitle);
        when(cb.asc(loweredTitle)).thenReturn(primary);
        when(cb.asc(id)).thenReturn(tieBreak);

        JobListingSpecification.create(search, option -> option.getKey()).toPredicate(job, query, cb);

        verify(query).orderBy(java.util.List.of(primary, tieBreak));
        search.setIsAsc(false);
        JobListingSpecification.create(search, option -> option.getKey()).toPredicate(job, query, cb);
        verify(cb).desc(loweredTitle);
    }

    @Test
    void sortsJobFunctionByLocalizedLabelWithStableTieBreak() {
        var search = new JobPositionSearchQuery();
        search.setOrderBy("job_function_name");
        search.setIsAsc(true);
        Root<JobPosition> job = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path<JobFunction> function = mock(Path.class);
        Path<Long> id = mock(Path.class);
        CriteriaBuilder.SimpleCase<JobFunction, String> labels = mock(CriteriaBuilder.SimpleCase.class);
        Expression<String> label = mock(Expression.class);
        Expression<String> lowered = mock(Expression.class);
        Order primary = mock(Order.class);
        Order tieBreak = mock(Order.class);
        doReturn(JobPosition.class).when(query).getResultType();
        when(job.<JobFunction>get("jobFunction")).thenReturn(function);
        when(job.<Long>get("id")).thenReturn(id);
        when(cb.<JobFunction, String>selectCase(function)).thenReturn(labels);
        when(labels.when(any(JobFunction.class), anyString())).thenReturn(labels);
        when(labels.otherwise("")).thenReturn(label);
        when(cb.lower(label)).thenReturn(lowered);
        when(cb.asc(lowered)).thenReturn(primary);
        when(cb.asc(id)).thenReturn(tieBreak);

        JobListingSpecification.create(search, option -> "localized-" + option.getKey()).toPredicate(job, query, cb);

        verify(labels).when(JobFunction.ENGINEERING, "localized-" + JobFunction.ENGINEERING.getKey());
        verify(query).orderBy(java.util.List.of(primary, tieBreak));
        search.setIsAsc(false);
        JobListingSpecification.create(search, option -> "localized-" + option.getKey()).toPredicate(job, query, cb);
        verify(cb).desc(lowered);
    }
}
