import { test } from 'node:test';
import assert from 'node:assert/strict';
import { summarizeTask, summaryLine, testedPhones, type DailyReport } from './reports.ts';

const report = (over: Partial<DailyReport>): DailyReport => ({
    date: '2026-12-07', device: 'd', phone: 'HP', appVersion: '1.11.0', updatedAt: 0, tasks: {}, tested: [], ...over,
});

const reports: DailyReport[] = [
    report({ device: 'a', phone: 'Samsung A15 · aaaa', tasks: { t1: { status: 'DONE' }, t2: { status: 'FAILED', reason: 'Tombol Install tidak ditemukan' } }, tested: ['com.x', 'com.y'] }),
    report({ device: 'b', phone: 'Oppo A5 · bbbb', tasks: { t1: { status: 'NEEDS_MANUAL', reason: 'Login belum diverifikasi' } }, tested: ['com.x'] }),
    report({ device: 'c', phone: 'Xiaomi · cccc', tasks: { t1: { status: 'RUNNING' } } }),
];

test('summarizeTask counts phones per outcome and lists them, problems first', () => {
    const s = summarizeTask(reports, 't1');
    assert.equal(s.done, 1);
    assert.equal(s.manual, 1);
    assert.equal(s.failed, 0);
    assert.equal(s.other, 1);
    assert.deepEqual(s.phones.map(p => p.phone), ['Oppo A5 · bbbb', 'Xiaomi · cccc', 'Samsung A15 · aaaa']);
    assert.equal(s.phones[0].reason, 'Login belum diverifikasi');
});

test('a task no phone reported has an empty summary and no line', () => {
    const s = summarizeTask(reports, 'nope');
    assert.equal(s.phones.length, 0);
    assert.equal(summaryLine(s), null);
});

test('summaryLine leaves out zero counts', () => {
    assert.equal(summaryLine(summarizeTask(reports, 't1')), 'HP: 1 selesai · 1 perlu manual · 1 belum');
    assert.equal(summaryLine(summarizeTask(reports, 't2')), 'HP: 1 gagal');
});

test('testedPhones counts phones that finished the Test of a package today', () => {
    assert.equal(testedPhones(reports, 'com.x'), 2);
    assert.equal(testedPhones(reports, 'com.y'), 1);
    assert.equal(testedPhones(reports, 'com.z'), 0);
});
