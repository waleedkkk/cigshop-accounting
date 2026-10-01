package com.cigshop.accounting.security

import com.cigshop.accounting.core.model.Role
import com.cigshop.accounting.core.security.PermissionPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionPolicyTest {
    @Test
    fun `super admin can access any user profile`() {
        assertTrue(PermissionPolicy.canAccessUserProfile(Role.SUPER_ADMIN, Role.SUPER_ADMIN))
        assertTrue(PermissionPolicy.canAccessUserProfile(Role.SUPER_ADMIN, Role.MANAGER))
        assertTrue(PermissionPolicy.canAccessUserProfile(Role.SUPER_ADMIN, Role.ACCOUNTANT))
    }

    @Test
    fun `manager cannot access super admin profile`() {
        assertFalse(PermissionPolicy.canAccessUserProfile(Role.MANAGER, Role.SUPER_ADMIN))
    }

    @Test
    fun `manager cannot access other profiles`() {
        assertFalse(PermissionPolicy.canAccessUserProfile(Role.MANAGER, Role.MANAGER))
        assertFalse(PermissionPolicy.canAccessUserProfile(Role.MANAGER, Role.ACCOUNTANT))
    }

    @Test
    fun `accountant cannot manage users`() {
        assertFalse(PermissionPolicy.canManageUsers(Role.ACCOUNTANT))
    }

    @Test
    fun `manager can manage users`() {
        assertTrue(PermissionPolicy.canManageUsers(Role.MANAGER))
    }

    @Test
    fun `accountant cannot access system settings`() {
        assertFalse(PermissionPolicy.canAccessSystemSettings(Role.ACCOUNTANT))
    }

    // --- Delivery Permissions ---

    @Test
    fun `super admin can manage deliveries`() {
        assertTrue(PermissionPolicy.canManageDeliveries(Role.SUPER_ADMIN))
    }

    @Test
    fun `manager can manage deliveries`() {
        assertTrue(PermissionPolicy.canManageDeliveries(Role.MANAGER))
    }

    @Test
    fun `accountant can manage deliveries`() {
        assertTrue(PermissionPolicy.canManageDeliveries(Role.ACCOUNTANT))
    }

    @Test
    fun `seller can manage deliveries`() {
        assertTrue(PermissionPolicy.canManageDeliveries(Role.SELLER))
    }

    @Test
    fun `viewer cannot manage deliveries`() {
        assertFalse(PermissionPolicy.canManageDeliveries(Role.VIEWER))
    }

    @Test
    fun `super admin can delete delivery`() {
        assertTrue(PermissionPolicy.canDeleteDelivery(Role.SUPER_ADMIN))
    }

    @Test
    fun `manager can delete delivery`() {
        assertTrue(PermissionPolicy.canDeleteDelivery(Role.MANAGER))
    }

    @Test
    fun `accountant cannot delete delivery`() {
        assertFalse(PermissionPolicy.canDeleteDelivery(Role.ACCOUNTANT))
    }

    @Test
    fun `seller cannot delete delivery`() {
        assertFalse(PermissionPolicy.canDeleteDelivery(Role.SELLER))
    }

    @Test
    fun `viewer cannot delete delivery`() {
        assertFalse(PermissionPolicy.canDeleteDelivery(Role.VIEWER))
    }
}
