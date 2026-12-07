import { test } from 'node:test';
import assert from 'node:assert/strict';
import { tabQuery, inTab, newestFirst, MASTER_TABS, type MasterTab } from './master-tabs.ts';
import type { MasterApp } from './firestore';

const app = (over: Partial<MasterApp>): MasterApp => ({
    clientName: 'ORD-1', platform: 'android', deviceCount: 12, earning: 0,
    status: 'PUBLISHED', createdAt: 0, updatedAt: 0, ...over,
});

const DATE = '2026-12-07';
const fixtures: MasterApp[] = (['DRAFT', 'PUBLISHED', 'ARCHIVED', 'DELETED'] as const).flatMap((status, i) => [
    app({ id: `${status}-plain`, status, createdAt: i * 10 + 1 }),
    app({ id: `${status}-rate`, status, rateDate: DATE, createdAt: i * 10 + 2 }),
    app({ id: `${status}-rate-other`, status, rateDate: '2026-12-08', createdAt: i * 10 + 3 }),
    app({ id: `${status}-delete`, status, deleteDate: DATE, createdAt: i * 10 + 4 }),
    app({ id: `${status}-warning`, status, warning: true, createdAt: i * 10 + 5 }),
]);

// What the Master page showed before: every master app read, then filtered per tab
// (getMasterApps() without a status already dropped DELETED).
function oldTab(all: MasterApp[], tab: MasterTab, date: string): MasterApp[] {
    const notDeleted = all.filter(a => a.status !== 'DELETED');
    switch (tab) {
        case 'ALL': return notDeleted.filter(a => a.status !== 'ARCHIVED');
        case 'DRAFT': case 'PUBLISHED': case 'ARCHIVED': return all.filter(a => a.status === tab);
        case 'RATE_TODAY': return notDeleted.filter(a => a.rateDate === date && a.status !== 'ARCHIVED');
        case 'DELETE_TODAY': return notDeleted.filter(a => a.deleteDate === date && a.status !== 'ARCHIVED');
        case 'WARNING': return notDeleted.filter(a => a.warning);
    }
}

// Stand-in for Firestore: the single where() a tab sends.
function runQuery(all: MasterApp[], tab: MasterTab, date: string): MasterApp[] {
    const q = tabQuery(tab, date);
    return all.filter(a => {
        const v = (a as unknown as Record<string, unknown>)[q.field];
        return q.op === 'in' ? (q.value as unknown[]).includes(v) : v === q.value;
    });
}

for (const tab of MASTER_TABS) {
    test(`tab ${tab}: narrow query + inTab shows the same apps as reading everything`, () => {
        const ids = (apps: MasterApp[]) => apps.map(a => a.id).sort();
        const now = runQuery(fixtures, tab, DATE).filter(a => inTab(a, tab, DATE));
        assert.deepEqual(ids(now), ids(oldTab(fixtures, tab, DATE)));
    });
}

test('ALL asks only for draft and published apps', () => {
    assert.deepEqual(tabQuery('ALL', DATE), { field: 'status', op: 'in', value: ['DRAFT', 'PUBLISHED'] });
});

test('date tabs query the date field, not the status', () => {
    assert.deepEqual(tabQuery('RATE_TODAY', DATE), { field: 'rateDate', op: '==', value: DATE });
    assert.deepEqual(tabQuery('DELETE_TODAY', DATE), { field: 'deleteDate', op: '==', value: DATE });
});

test('newestFirst sorts by createdAt descending without mutating', () => {
    const list = [app({ id: 'a', createdAt: 1 }), app({ id: 'b', createdAt: 3 }), app({ id: 'c', createdAt: 2 })];
    assert.deepEqual(newestFirst(list).map(a => a.id), ['b', 'c', 'a']);
    assert.deepEqual(list.map(a => a.id), ['a', 'b', 'c']);
});
