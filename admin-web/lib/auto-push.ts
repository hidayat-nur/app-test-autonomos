import type { DailyTask, MasterApp } from './firestore';

const WIB_OFFSET_MS = 7 * 60 * 60 * 1000;

// Today's date (YYYY-MM-DD) in WIB — the server runs in UTC.
export function wibToday(now: number = Date.now()): string {
    return new Date(now + WIB_OFFSET_MS).toISOString().slice(0, 10);
}

// Apps without a RATE_APP task on `date` yet. Matched the way tasks are written
// (package, else app name), so two masters with the same package count as one.
export function notYetPushedToRating(apps: MasterApp[], existingTasks: DailyTask[], date: string): MasterApp[] {
    const pushed = new Set(
        existingTasks
            .filter(t => t.taskType === 'RATE_APP' && t.date === date)
            .map(t => t.packageName || t.appName)
    );
    return apps.filter(a => !pushed.has(a.packageName || a.appName || a.clientName || 'Unknown'));
}

// Same targets as the "Dorong ke Rating" button, minus apps already pushed for that date.
export function pickRatingToPush(apps: MasterApp[], existingTasks: DailyTask[], date: string): MasterApp[] {
    const scheduled = apps.filter(a => a.rateDate === date && a.status !== 'DELETED' && a.status !== 'ARCHIVED');
    return notYetPushedToRating(scheduled, existingTasks, date);
}

export interface PlayCheck {
    app: MasterApp;
    status: number;   // -1 when the request itself failed
    finalUrl: string;
    body: string;
}

// The public Play Store page exists — what link_checker.py reports as "OK".
// Requires a real app page (name tag + package), not just any 200 from Google.
export function isPublicPlayPage(check: PlayCheck): boolean {
    return check.status === 200 &&
        check.finalUrl.startsWith('https://play.google.com/store/apps/details') &&
        !!check.app.packageName && check.body.includes(check.app.packageName) &&
        check.body.includes('itemprop="name"');
}

const MAX_FAILED_SHARE = 0.1;   // more failures than this looks like Google blocking us
const MAX_PUBLIC_SHARE = 0.25;  // far above the usual handful — likely not real app pages
const MAX_PUBLIC_COUNT = 20;    // a normal day is under 10

// Apps to uninstall, or an abort reason when the run looks unreliable (then nothing is uninstalled).
// A 200 that isn't a real app page (consent, captcha) counts as a failure, not as "not public".
export function decideUninstall(checks: PlayCheck[]): { targets: MasterApp[]; abort?: string } {
    const targets = checks.filter(isPublicPlayPage).map(c => c.app);
    const failed = checks.filter(c => c.status !== 404 && !isPublicPlayPage(c)).length;
    if (failed > checks.length * MAX_FAILED_SHARE) {
        return { targets: [], abort: `${failed}/${checks.length} cek Play Store gagal` };
    }
    if (targets.length > MAX_PUBLIC_COUNT || targets.length > checks.length * MAX_PUBLIC_SHARE) {
        return { targets: [], abort: `${targets.length}/${checks.length} app terbaca publik, tidak wajar` };
    }
    return { targets };
}
