package com.apargo.services.audit.application.query;

import java.util.Set;

/**
 * Which organizations a query may read. Built from trusted headers, or, on the system routes, from the
 * gateway's permission check; a request parameter can only narrow it.
 *
 * @param orgIds           the organizations; empty = no data at all; {@code null} = no organization condition
 * @param allOrganizations true when reading every organization is intended (system routes). With
 *                         {@code orgIds == null} and this false, a search must be narrowed by another id
 */
public record OrgScope(Set<Long> orgIds, boolean allOrganizations) {

    public OrgScope {
        orgIds = orgIds == null ? null : Set.copyOf(orgIds);
    }

    /** One organization, or, for {@code null} (internal callers only), none given. */
    public static OrgScope of(Long orgId) {
        return new OrgScope(orgId == null ? null : Set.of(orgId), false);
    }

    /** The caller's organizations, narrowed to {@code requested}; one that is not the caller's gives no data. */
    public static OrgScope within(Set<Long> allowed, Long requested) {
        if (requested == null) {
            return new OrgScope(allowed, false);
        }
        return new OrgScope(allowed.contains(requested) ? Set.of(requested) : Set.of(), false);
    }

    /** Every organization and platform-level data (organization 0), or only {@code requested}. */
    public static OrgScope system(Long requested) {
        return new OrgScope(requested == null ? null : Set.of(requested), true);
    }

    /** True when neither an organization nor "all organizations" was given. */
    public boolean missing() {
        return orgIds == null && !allOrganizations;
    }
}
