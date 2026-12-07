import type { MasterApp } from './firestore';

// Master page tabs. Each tab reads only its own slice of master_apps (one where() on one field, no orderBy, so no
// composite index): reading the whole collection per page load used up the daily Firestore read quota.

export const MASTER_TABS = ['ALL', 'DRAFT', 'PUBLISHED', 'ARCHIVED', 'RATE_TODAY', 'DELETE_TODAY', 'WARNING'] as const;
export type MasterTab = typeof MASTER_TABS[number];

export interface TabQuery {
    field: 'status' | 'rateDate' | 'deleteDate' | 'warning';
    op: '==' | 'in';
    value: string | boolean | string[];
}

/** The single Firestore filter a tab sends; [inTab] finishes the job on the (small) result. */
export function tabQuery(tab: MasterTab, date: string): TabQuery {
    switch (tab) {
        case 'ALL': return { field: 'status', op: 'in', value: ['DRAFT', 'PUBLISHED'] };
        case 'DRAFT': case 'PUBLISHED': case 'ARCHIVED': return { field: 'status', op: '==', value: tab };
        case 'RATE_TODAY': return { field: 'rateDate', op: '==', value: date };
        case 'DELETE_TODAY': return { field: 'deleteDate', op: '==', value: date };
        case 'WARNING': return { field: 'warning', op: '==', value: true };
    }
}

const active = (a: MasterApp) => a.status !== 'DELETED' && a.status !== 'ARCHIVED';

/** Whether [app] belongs on [tab] for [date] — the rules the page always used. */
export function inTab(app: MasterApp, tab: MasterTab, date: string): boolean {
    switch (tab) {
        case 'ALL': return active(app);
        case 'DRAFT': case 'PUBLISHED': case 'ARCHIVED': return app.status === tab;
        case 'RATE_TODAY': return app.rateDate === date && active(app);
        case 'DELETE_TODAY': return app.deleteDate === date && active(app);
        case 'WARNING': return !!app.warning && app.status !== 'DELETED';
    }
}

export function newestFirst(apps: MasterApp[]): MasterApp[] {
    return [...apps].sort((a, b) => b.createdAt - a.createdAt);
}
