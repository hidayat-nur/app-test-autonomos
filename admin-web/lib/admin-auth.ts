import { timingSafeEqual } from 'node:crypto';

/**
 * Basic Auth for the admin pages (v1.14): any username, the password from ADMIN_PASSWORD. No password set = open,
 * so a missing env var never locks the owner out of the admin. /api routes have their own tokens.
 */
export function isAdminAuthorized(header: string | null, password: string | undefined): boolean {
    if (!password) return true;
    if (!header?.startsWith('Basic ')) return false;
    const decoded = Buffer.from(header.slice(6), 'base64').toString('utf8');
    const given = Buffer.from(decoded.slice(decoded.indexOf(':') + 1));
    const expected = Buffer.from(password);
    return given.length === expected.length && timingSafeEqual(given, expected);
}
