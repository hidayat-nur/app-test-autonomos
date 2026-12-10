import { test } from 'node:test';
import assert from 'node:assert/strict';
import { isAdminAuthorized } from './admin-auth.ts';

const basic = (user: string, pass: string) => `Basic ${Buffer.from(`${user}:${pass}`).toString('base64')}`;

test('the right password with any username opens the admin', () => {
    assert.equal(isAdminAuthorized(basic('owner', 's3cret:x'), 's3cret:x'), true);
    assert.equal(isAdminAuthorized(basic('', 's3cret:x'), 's3cret:x'), true);
});

test('a wrong, missing or non-Basic header is refused', () => {
    assert.equal(isAdminAuthorized(basic('owner', 'wrong'), 's3cret'), false);
    assert.equal(isAdminAuthorized(null, 's3cret'), false);
    assert.equal(isAdminAuthorized('Bearer s3cret', 's3cret'), false);
    assert.equal(isAdminAuthorized(basic('owner', 's3cret2'), 's3cret'), false);
});

test('no password configured = not locked (a missing env never locks the owner out)', () => {
    assert.equal(isAdminAuthorized(null, undefined), true);
    assert.equal(isAdminAuthorized(null, ''), true);
});
