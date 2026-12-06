import type { DailyTask, MasterApp } from './firestore';

const WIB_OFFSET_MS = 7 * 60 * 60 * 1000;

// Today's date (YYYY-MM-DD) in WIB — the server runs in UTC.
export function wibToday(now: number = Date.now()): string {
    return new Date(now + WIB_OFFSET_MS).toISOString().slice(0, 10);
}

// Same targets as the "Dorong ke Rating" button, minus apps already pushed for that date.
export function pickRatingToPush(apps: MasterApp[], existingTasks: DailyTask[], date: string): MasterApp[] {
    const pushed = new Set(
        existingTasks
            .filter(t => t.taskType === 'RATE_APP' && t.date === date)
            .map(t => t.packageName || t.appName)
    );
    return apps.filter(a =>
        a.rateDate === date &&
        a.status !== 'DELETED' &&
        a.status !== 'ARCHIVED' &&
        !pushed.has(a.packageName || a.appName || a.clientName || 'Unknown')
    );
}
