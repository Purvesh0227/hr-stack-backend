package com.hrstack.hr_stack.security;

public final class Roles {

    public static final String SYSTEM_ADMIN = "SYSTEM_ADMIN";
    public static final String ADMIN = "ADMIN";
    public static final String EMPLOYEE = "EMPLOYEE";

    private Roles() {
    }

    public static boolean isSystemAdmin(String role) {
        return SYSTEM_ADMIN.equalsIgnoreCase(role);
    }
}