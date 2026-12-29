package com.bankingsystem.contract;

public final class WorldPolicy {

    public static final String OPERATOR_ROLE = "ADMIN";
    public static final String CUSTOMER_ROLE = "CUSTOMER";
    public static final String SERVICE_ROLE = "SERVICE";

    public static final String OPERATOR_WORLD = "OPERATOR";
    public static final String CUSTOMER_WORLD = "CUSTOMER";
    public static final String SERVICE_WORLD = "SERVICE";

    public static final String CODE_OPERATOR_ON_CUSTOMER_API = "OPERATOR_SESSION_ON_CUSTOMER_API";
    public static final String CODE_CUSTOMER_ON_OPERATOR_API = "CUSTOMER_SESSION_ON_OPERATOR_API";

    private static final String API_ROOT = "/api/v1/";
    private static final String ADMIN_ROOT = "/api/v1/admin";
    private static final String AUTH_ROOT = "/api/v1/auth";
    private static final String INTERNAL_ROOT = "/api/v1/internal";

    private static final String OPERATOR_ON_CUSTOMER_API =
            "This is the customer API. An operations session works through the operations console, not here.";
    private static final String CUSTOMER_ON_OPERATOR_API =
            "This is the operations API. Sign in on the operations console to use it.";

    private WorldPolicy() {
    }

    public static String worldOf(String role) {
        if (OPERATOR_ROLE.equals(role)) {
            return OPERATOR_WORLD;
        }
        if (SERVICE_ROLE.equals(role)) {
            return SERVICE_WORLD;
        }
        return CUSTOMER_WORLD;
    }

    public static boolean isOperator(String role) {
        return OPERATOR_WORLD.equals(worldOf(role));
    }

    public static boolean isService(String role) {
        return SERVICE_WORLD.equals(worldOf(role));
    }

    public static boolean isOperatorPath(String path) {
        String api = apiPath(path);
        return api != null && (api.equals(ADMIN_ROOT) || api.startsWith(ADMIN_ROOT + "/"));
    }

    public static boolean isSharedPath(String path) {
        String api = apiPath(path);
        return api != null && (api.equals(AUTH_ROOT) || api.startsWith(AUTH_ROOT + "/"));
    }

    public static boolean isInternalPath(String path) {
        String api = apiPath(path);
        return api != null && (api.equals(INTERNAL_ROOT) || api.startsWith(INTERNAL_ROOT + "/"));
    }

    public static boolean refuses(String role, String path) {
        if (apiPath(path) == null) {
            return false;
        }
        if (isService(role)) {
            return false;
        }
        if (isInternalPath(path)) {
            return true;
        }
        if (isSharedPath(path)) {
            return false;
        }
        boolean operatorPath = isOperatorPath(path);
        return isOperator(role) ? !operatorPath : operatorPath;
    }

    public static String refusalCode(String role) {
        return isOperator(role) ? CODE_OPERATOR_ON_CUSTOMER_API : CODE_CUSTOMER_ON_OPERATOR_API;
    }

    public static String refusalMessage(String role) {
        return isOperator(role) ? OPERATOR_ON_CUSTOMER_API : CUSTOMER_ON_OPERATOR_API;
    }

    private static String apiPath(String path) {
        if (path == null) {
            return null;
        }
        int at = path.indexOf(API_ROOT);
        return at < 0 ? null : path.substring(at);
    }
}
