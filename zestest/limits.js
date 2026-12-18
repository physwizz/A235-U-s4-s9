// Numbers the Worker uses in more than one place, kept in one file instead of scattered as literals.
export const LIMITS = {
    MAX_BODY: 100 * 1024,          // bytes: biggest request body accepted (guard.js)
    LOGIN_FAILS_BEFORE_LOCK: 5,    // wrong passwords from one IP (per day) before the lockout starts (auth-routes.js)
    LOCK_BASE_S: 60,               // first lockout; doubles each further failure
    LOCK_MAX_S: 86400,             // ... up to a day
    FAIL_WINDOW_S: 86400,          // how long a failed login is remembered
    SUGGESTION_PER_IP_DAY: 10,     // suggestions one IP may send in 24 hours (on top of 1 a minute)
    SUGGESTION_MAX: 1000,          // characters
    SUGGESTION_NAME_MAX: 60,
    BACKUP_CODES: 8,               // 2FA backup codes per set
};
