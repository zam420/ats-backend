package com.deepconnect.ats.department.service;

import com.deepconnect.ats.auth.dto.LoggedInUserDetails;
import com.deepconnect.ats.common.enums.CustomExceptionType;
import com.deepconnect.ats.common.exception.CustomException;
import com.deepconnect.ats.department.dto.DepartmentReq;
import com.deepconnect.ats.department.model.Department;
import com.deepconnect.ats.department.repo.DepartmentRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DepartmentHierarchyTest {
    private final DepartmentRepository repository = mock(DepartmentRepository.class);
    private final DepartmentAccessService access = mock(DepartmentAccessService.class);
    private final DepartmentService service = new DepartmentService(repository, access);

    @BeforeEach
    void authenticate() {
        var user = new LoggedInUserDetails(2L, 7L, "user", "user@example.test", "User", false, false, List.of());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
    }

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    private Department department(long id, String publicId, String name) {
        var result = new Department();
        result.setId(id);
        result.setPublicId(publicId);
        result.setTenantId(2L);
        result.setName(name);
        return result;
    }

    @Test
    void createUsesLockedTenantParentAndRejectsMissingParent() {
        var parent = department(10L, "parent", "Engineering");
        when(repository.findActiveForUpdate("parent", 2L)).thenReturn(Optional.of(parent));
        when(repository.save(any(Department.class))).thenAnswer(call -> {
            Department child = call.getArgument(0);
            assertEquals(10L, child.getParentDepartmentId());
            assertEquals("parent", child.getParentDepartmentPublicId());
            assertEquals("Engineering", child.getParentDepartmentName());
            child.setPublicId("child");
            return child;
        });
        var req = new DepartmentReq();
        req.setName("Team");
        req.setParentId("parent");
        assertEquals("child", service.create(req));
        req.setParentId("foreign");
        assertEquals(CustomException.getFullMessageKey(CustomExceptionType.DEPARTMENT_INVALID_PARENT),
                assertThrows(CustomException.class, () -> service.create(req)).getMessageKey());
    }

    @Test
    void cannotDeleteParentWithChildrenAndRenameUpdatesChildMetadata() {
        var parent = department(10L, "parent", "Engineering");
        var child = department(11L, "child", "Team");
        when(repository.findActiveForUpdate("parent", 2L)).thenReturn(Optional.of(parent));
        when(repository.existsByTenantIdAndParentDepartmentIdAndDeactivatedFalse(2L, 10L)).thenReturn(true);
        assertEquals(CustomException.getFullMessageKey(CustomExceptionType.DEPARTMENT_HAS_CHILDREN),
                assertThrows(CustomException.class, () -> service.deactivate("parent")).getMessageKey());
        assertFalse(Boolean.TRUE.equals(parent.getDeactivated()));
        when(repository.findByTenantIdAndParentDepartmentIdAndDeactivatedFalse(2L, 10L)).thenReturn(List.of(child));
        when(repository.save(parent)).thenReturn(parent);
        var req = new DepartmentReq();
        req.setId("parent");
        req.setName("Product");
        service.update(req);
        assertEquals("Product", child.getParentDepartmentName());
        verify(repository).saveAll(List.of(child));
        req.setParentId("child");
        assertThrows(CustomException.class, () -> service.update(req));
    }

    @Test
    void leafCanBeDeactivated() {
        var leaf = department(11L, "leaf", "Team");
        when(repository.findActiveForUpdate("leaf", 2L)).thenReturn(Optional.of(leaf));
        service.deactivate("leaf");
        assertTrue(leaf.getDeactivated());
        verify(repository).save(leaf);
    }
}
