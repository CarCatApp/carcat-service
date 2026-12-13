package com.carland.carland_service.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class BusinessUserIdRequest extends HttpServletRequestWrapper {

    private final String businessUserId;

    public BusinessUserIdRequest(HttpServletRequest request, String businessUserId) {
        super(request);
        this.businessUserId = businessUserId;
    }

    @Override
    public String getHeader(String name) {
        if (BusinessAccessClaims.HEADER.equalsIgnoreCase(name)) {
            return businessUserId;
        }
        return super.getHeader(name);
    }

    @Override
    public Enumeration<String> getHeaders(String name) {
        if (BusinessAccessClaims.HEADER.equalsIgnoreCase(name)) {
            return Collections.enumeration(List.of(businessUserId));
        }
        return super.getHeaders(name);
    }

    @Override
    public Enumeration<String> getHeaderNames() {
        Set<String> names = new LinkedHashSet<>();
        Enumeration<String> existing = super.getHeaderNames();
        while (existing != null && existing.hasMoreElements()) {
            names.add(existing.nextElement());
        }
        names.add(BusinessAccessClaims.HEADER);
        return Collections.enumeration(new ArrayList<>(names));
    }
}
