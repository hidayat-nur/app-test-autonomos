import { test } from 'node:test';
import assert from 'node:assert/strict';
import { earningsRange, inRange } from './earnings-range.ts';

const now = new Date(2026, 11, 7, 10, 30); // 7 Dec 2026 10.30 local
const picker = { year: 2026, month: 10, date: '2026-11-20' };
const at = (y: number, m: number, d: number) => new Date(y, m, d).getTime();

test('each quick filter maps to the createdAt window the page always used', () => {
    assert.deepEqual(earningsRange('TODAY', now, picker), { start: at(2026, 11, 7) });
    assert.deepEqual(earningsRange('YESTERDAY', now, picker), { start: at(2026, 11, 6), end: at(2026, 11, 7) });
    assert.deepEqual(earningsRange('DAY', now, picker), { start: at(2026, 10, 20), end: at(2026, 10, 21) });
    assert.deepEqual(earningsRange('THIS_MONTH', now, picker), { start: at(2026, 11, 1) });
    assert.deepEqual(earningsRange('THIS_YEAR', now, picker), { start: at(2026, 0, 1) });
    assert.deepEqual(earningsRange('CUSTOM', now, picker), { start: at(2026, 10, 1), end: at(2026, 11, 1) });
    assert.equal(earningsRange('ALL_TIME', now, picker), null);
});

test('inRange: start inclusive, end exclusive, no range = everything', () => {
    const r = { start: 10, end: 20 };
    assert.equal(inRange(10, r), true);
    assert.equal(inRange(19, r), true);
    assert.equal(inRange(20, r), false);
    assert.equal(inRange(9, r), false);
    assert.equal(inRange(5, { start: 1 }), true);
    assert.equal(inRange(0, null), true);
});
