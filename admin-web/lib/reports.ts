// What each tester phone reports about its day (Fase 3 P3): daily_reports/{date}_{deviceId}, written by
// the Android app. Pure helpers here so the summaries are tested without Firestore.

export type ReportStatus = 'PENDING' | 'RUNNING' | 'DONE' | 'FAILED' | 'NEEDS_MANUAL' | 'SKIPPED';

export interface DailyReport {
    date: string;
    device: string;
    /** "Samsung SM-A155F · 7f2c" */
    phone: string;
    appVersion: string;
    updatedAt: number;
    tasks: Record<string, { status: ReportStatus; reason?: string }>;
    /** Packages whose Test finished on this phone today. */
    tested: string[];
    /** Active ms per stage: UNINSTALL, INSTALL, UPDATE, RATE, TEST. */
    stages?: Record<string, number>;
    /** Active web apps installed on the phone (app v1.13.1+). */
    installed?: string[];
}

export interface PhoneOutcome {
    device: string;
    phone: string;
    status: ReportStatus;
    reason?: string;
}

export interface TaskSummary {
    done: number;
    manual: number;
    failed: number;
    /** Reported but not finished yet (pending, running, skipped). */
    other: number;
    /** Problems first, so the owner sees who needs a nudge. */
    phones: PhoneOutcome[];
}

const ORDER: Record<ReportStatus, number> = { FAILED: 0, NEEDS_MANUAL: 1, RUNNING: 2, PENDING: 2, SKIPPED: 2, DONE: 3 };

export function summarizeTask(reports: DailyReport[], taskId: string): TaskSummary {
    const phones: PhoneOutcome[] = reports
        .filter(r => r.tasks?.[taskId])
        .map(r => ({ device: r.device, phone: r.phone, status: r.tasks[taskId].status, reason: r.tasks[taskId].reason }))
        .sort((a, b) => ORDER[a.status] - ORDER[b.status] || a.phone.localeCompare(b.phone) || a.device.localeCompare(b.device));
    const count = (s: ReportStatus) => phones.filter(p => p.status === s).length;
    const done = count('DONE'), manual = count('NEEDS_MANUAL'), failed = count('FAILED');
    return { done, manual, failed, other: phones.length - done - manual - failed, phones };
}

/** "HP: 8 selesai · 2 perlu manual · 1 gagal"; null when no phone reported the task. */
export function summaryLine(s: TaskSummary): string | null {
    if (s.phones.length === 0) return null;
    const parts = [
        s.done && `${s.done} selesai`,
        s.manual && `${s.manual} perlu manual`,
        s.failed && `${s.failed} gagal`,
        s.other && `${s.other} belum`,
    ].filter(Boolean);
    return `HP: ${parts.join(' · ')}`;
}

export function testedPhones(reports: DailyReport[], packageName: string): number {
    return reports.filter(r => r.tested?.includes(packageName)).length;
}

const STATUSES = Object.keys(ORDER) as ReportStatus[];
const isObject = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);

/** A Firestore doc as a usable report, or null. Unknown statuses read as PENDING; a broken task entry is dropped. */
export function normalizeReport(raw: unknown): DailyReport | null {
    if (!isObject(raw) || typeof raw.phone !== 'string' || !isObject(raw.tasks)) return null;
    const tasks: DailyReport['tasks'] = {};
    for (const [id, t] of Object.entries(raw.tasks)) {
        if (!isObject(t)) continue;
        const status = STATUSES.includes(t.status as ReportStatus) ? (t.status as ReportStatus) : 'PENDING';
        tasks[id] = typeof t.reason === 'string' ? { status, reason: t.reason } : { status };
    }
    return {
        date: String(raw.date ?? ''),
        device: String(raw.device ?? raw.phone),
        phone: raw.phone,
        appVersion: String(raw.appVersion ?? ''),
        updatedAt: Number(raw.updatedAt ?? 0),
        tasks,
        tested: Array.isArray(raw.tested) ? raw.tested.filter((p): p is string => typeof p === 'string') : [],
        stages: isObject(raw.stages) ? (raw.stages as Record<string, number>) : undefined,
        installed: Array.isArray(raw.installed) ? raw.installed.filter((p): p is string => typeof p === 'string') : undefined,
    };
}

export const STATUS_LABEL: Record<ReportStatus, string> = {
    DONE: 'Selesai', NEEDS_MANUAL: 'Perlu manual', FAILED: 'Gagal', RUNNING: 'Berjalan', PENDING: 'Belum', SKIPPED: 'Dilewati',
};
