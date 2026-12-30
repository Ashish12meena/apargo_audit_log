package com.apargo.services.audit.api.context;

import java.util.LinkedHashSet;
import java.util.Set;

import com.apargo.services.audit.common.constant.ApiHeaders;
import com.apargo.services.audit.common.error.ApiException;
import com.apargo.services.audit.common.error.ErrorCode;

/**
 * The organizations an organization route covers: {@code X-Org-Ids} when the gateway sends it (an
 * organization with its children), otherwise {@code X-Org-Id}.
 */
public final class CallerOrganizations {

    private CallerOrganizations() {
    }

    public static Set<Long> from(RequestContext context, String orgIdsHeader) {
        if (orgIdsHeader == null || orgIdsHeader.isBlank()) {
            return Set.of(context.orgId());
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (String part : orgIdsHeader.split(",", -1)) {
            ids.add(positive(part.trim()));
        }
        return ids;
    }

    /** 0 is platform-level data, which organization users never see. */
    private static long positive(String value) {
        try {
            long id = Long.parseLong(value);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException e) {
            // reported below
        }
        throw new ApiException(ErrorCode.BAD_REQUEST,
                ApiHeaders.ORG_IDS + " must be positive numbers separated by commas");
    }
}
