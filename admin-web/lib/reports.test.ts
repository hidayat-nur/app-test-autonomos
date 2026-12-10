import { test } from 'node:test';
import assert from 'node:assert/strict';
import { normalizeReport, summarizeTask, summaryLine, testedPhones, type DailyReport } from './reports.ts';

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

// Rules are open until Fase 4 and old app versions may write another shape: a bad doc must not crash Jadwal.
test('normalizeReport drops unusable docs and repairs odd fields', () => {
    assert.equal(normalizeReport({ phone: 42, tasks: {} }), null);
    assert.equal(normalizeReport({ phone: 'HP', tasks: 'x' }), null);
    assert.equal(normalizeReport(null), null);
    const r = normalizeReport({ phone: 'HP · 1', device: 'd1', tasks: { t: { status: 'WEIRD' }, u: 7 }, tested: 'com.x' })!;
    assert.deepEqual(r.tasks, { t: { status: 'PENDING' } });
    assert.deepEqual(r.tested, []);
    assert.equal(summaryLine(summarizeTask([r], 't')), 'HP: 1 belum');
});

// v1.13.1: active web apps installed on the phone; absent on older app versions.
test('normalizeReport keeps installed apps only when the phone sent them', () => {
    assert.deepEqual(normalizeReport({ phone: 'HP', tasks: {}, installed: ['a.app', 3, 'b.app'] })!.installed, ['a.app', 'b.app']);
    assert.equal(normalizeReport({ phone: 'HP', tasks: {} })!.installed, undefined);
});

test('phones with the same label stay apart by device', () => {
    const twins = [report({ device: 'a', phone: 'Same · 1', tasks: { t: { status: 'DONE' } } }), report({ device: 'b', phone: 'Same · 1', tasks: { t: { status: 'DONE' } } })];
    assert.deepEqual(summarizeTask(twins, 't').phones.map(p => p.device), ['a', 'b']);
});
