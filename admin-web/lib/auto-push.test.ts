import { test } from 'node:test';
import assert from 'node:assert/strict';
import { wibToday, pickRatingToPush, notYetPushedToRating, isPublicPlayPage, decideUninstall, type PlayCheck } from './auto-push.ts';
import type { DailyTask, MasterApp } from './firestore';

const app = (over: Partial<MasterApp>): MasterApp => ({
    clientName: 'ORD-1', platform: 'android', deviceCount: 12, earning: 0,
    status: 'PUBLISHED', createdAt: 0, updatedAt: 0, ...over,
});
const task = (over: Partial<DailyTask>): DailyTask => ({
    date: '2026-12-06', appName: 'X', packageName: 'com.x', taskType: 'RATE_APP',
    playStoreUrl: '', acceptUrl: '', createdAt: 0, ...over,
});

test('wibToday uses UTC+7', () => {
    assert.equal(wibToday(Date.parse('2026-12-06T07:00:00Z')), '2026-12-06'); // 14.00 WIB
    assert.equal(wibToday(Date.parse('2026-12-06T16:59:00Z')), '2026-12-06'); // 23.59 WIB
    assert.equal(wibToday(Date.parse('2026-12-06T17:00:00Z')), '2026-12-07'); // 00.00 WIB
});

test('picks only today, skipping deleted and archived', () => {
    const apps = [
        app({ id: 'a', packageName: 'com.a', rateDate: '2026-12-06' }),
        app({ id: 'b', packageName: 'com.b', rateDate: '2026-12-07' }),
        app({ id: 'c', packageName: 'com.c', rateDate: '2026-12-06', status: 'ARCHIVED' }),
        app({ id: 'd', packageName: 'com.d', rateDate: '2026-12-06', status: 'DELETED' }),
        app({ id: 'e', packageName: 'com.e', rateDate: '2026-12-06', status: 'DRAFT' }),
    ];
    assert.deepEqual(pickRatingToPush(apps, [], '2026-12-06').map(a => a.id), ['a', 'e']);
});

test('skips apps already pushed to rating for that date', () => {
    const apps = [
        app({ id: 'a', packageName: 'com.a', rateDate: '2026-12-06' }),
        app({ id: 'b', packageName: 'com.b', rateDate: '2026-12-06' }),
        app({ id: 'n', appName: 'NoPkg', rateDate: '2026-12-06' }),
    ];
    const tasks = [
        task({ packageName: 'com.a' }),
        task({ packageName: '', appName: 'NoPkg' }),
        task({ packageName: 'com.b', taskType: 'TEST_APP' }),
        task({ packageName: 'com.b', date: '2026-12-05' }),
    ];
    assert.deepEqual(pickRatingToPush(apps, tasks, '2026-12-06').map(a => a.id), ['b']);
});

test('manual push skips apps the cron already pushed for the target date', () => {
    const apps = [
        app({ id: 'a', packageName: 'com.a', rateDate: '2026-12-06' }),
        app({ id: 'b', packageName: 'com.b', rateDate: '2026-12-06' }),
    ];
    const tasks = [task({ packageName: 'com.a' })];
    assert.deepEqual(notYetPushedToRating(apps, tasks, '2026-12-06').map(a => a.id), ['b']);
    assert.deepEqual(notYetPushedToRating(apps, tasks, '2026-12-07').map(a => a.id), ['a', 'b']);
});

const PLAY = 'https://play.google.com/store/apps/details?id=';
const check = (pkg: string, status: number, over: Partial<PlayCheck> = {}): PlayCheck => ({
    app: app({ id: pkg, packageName: pkg }), status, finalUrl: PLAY + pkg, body: status === 200 ? `<html><h1 itemprop="name">App</h1>${pkg}</html>` : '', ...over,
});

test('public = 200 on the Play detail page that mentions the package', () => {
    assert.equal(isPublicPlayPage(check('com.a', 200)), true);
    assert.equal(isPublicPlayPage(check('com.a', 404)), false);
    assert.equal(isPublicPlayPage(check('com.a', 200, { finalUrl: 'https://consent.google.com/x' })), false);
    assert.equal(isPublicPlayPage(check('com.a', 200, { body: '<html>other</html>' })), false);
    assert.equal(isPublicPlayPage(check('com.a', 200, { body: '<a href="?id=com.a">not an app page</a>' })), false);
});

test('uninstalls the public apps on a normal run', () => {
    const checks = [check('com.a', 200), ...Array.from({ length: 9 }, (_, i) => check(`com.n${i}`, 404))];
    const r = decideUninstall(checks);
    assert.equal(r.abort, undefined);
    assert.deepEqual(r.targets.map(a => a.id), ['com.a']);
});

test('aborts everything when Google looks like it is blocking', () => {
    const checks = [check('com.a', 200), check('com.b', 429), check('com.c', -1), ...Array.from({ length: 7 }, (_, i) => check(`com.n${i}`, 404))];
    const r = decideUninstall(checks);
    assert.deepEqual(r.targets, []);
    assert.match(r.abort!, /gagal/);
});

test('aborts when an implausible share of apps reads as public', () => {
    const checks = [...Array.from({ length: 3 }, (_, i) => check(`com.p${i}`, 200)), ...Array.from({ length: 7 }, (_, i) => check(`com.n${i}`, 404))];
    const r = decideUninstall(checks);
    assert.deepEqual(r.targets, []);
    assert.match(r.abort!, /tidak wajar/);
});

test('a 200 that is not an app page counts as failed, so a consent wall aborts', () => {
    const consent = (pkg: string) => check(pkg, 200, { body: '<html>consent</html>' });
    const checks = [consent('com.a'), consent('com.b'), ...Array.from({ length: 8 }, (_, i) => check(`com.n${i}`, 404))];
    assert.match(decideUninstall(checks).abort!, /gagal/);
});

test('aborts above the hard cap even when the share looks fine', () => {
    const checks = [...Array.from({ length: 21 }, (_, i) => check(`com.p${i}`, 200)), ...Array.from({ length: 200 }, (_, i) => check(`com.n${i}`, 404))];
    assert.match(decideUninstall(checks).abort!, /tidak wajar/);
});
