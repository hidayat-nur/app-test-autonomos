// Earnings quick filters as a createdAt window. The page asks Firestore for that window only
// (the whole master_apps collection is thousands of reads), then filters the same way.

export type QuickFilter = 'TODAY' | 'YESTERDAY' | 'THIS_MONTH' | 'THIS_YEAR' | 'ALL_TIME' | 'CUSTOM' | 'DAY';

/** [start, end) in ms; no end = up to now. */
export interface CreatedRange { start: number; end?: number }

/** [picker]: month is 0-based (CUSTOM), date is YYYY-MM-DD (DAY). Null = all time. */
export function earningsRange(filter: QuickFilter, now: Date, picker: { year: number; month: number; date: string }): CreatedRange | null {
    const y = now.getFullYear(), m = now.getMonth(), d = now.getDate();
    const ms = (yy: number, mm: number, dd: number) => new Date(yy, mm, dd).getTime();
    switch (filter) {
        case 'TODAY': return { start: ms(y, m, d) };
        case 'YESTERDAY': return { start: ms(y, m, d - 1), end: ms(y, m, d) };
        case 'DAY': {
            const [py, pm, pd] = picker.date.split('-').map(Number);
            return { start: ms(py, pm - 1, pd), end: ms(py, pm - 1, pd + 1) };
        }
        case 'THIS_MONTH': return { start: ms(y, m, 1) };
        case 'THIS_YEAR': return { start: ms(y, 0, 1) };
        case 'CUSTOM': return { start: ms(picker.year, picker.month, 1), end: ms(picker.year, picker.month + 1, 1) };
        case 'ALL_TIME': return null;
    }
}

export function inRange(createdAt: number, range: CreatedRange | null): boolean {
    return !range || (createdAt >= range.start && (range.end === undefined || createdAt < range.end));
}
