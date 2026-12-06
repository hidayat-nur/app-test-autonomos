import { test } from 'node:test';
import assert from 'node:assert/strict';
import { isAppAuthorized, isValidDeviceId, sanitizeChatBody, quotaVerdict, isUpstreamUnbilled, MAX_TOKENS_CAP, MODEL, MAX_TEXT, MAX_IMAGE } from './ai-proxy.ts';

const req = (headers: Record<string, string>) => new Request('https://x/api/ai/chat', { method: 'POST', headers });

test('only the app token is accepted', () => {
    assert.equal(isAppAuthorized(req({ authorization: 'Bearer s3cret' }), 's3cret'), true);
    assert.equal(isAppAuthorized(req({ authorization: 'Bearer wrong' }), 's3cret'), false);
    assert.equal(isAppAuthorized(req({}), 's3cret'), false);
    // An unset token never opens the proxy.
    assert.equal(isAppAuthorized(req({ authorization: 'Bearer ' }), undefined), false);
    assert.equal(isAppAuthorized(req({ authorization: 'Bearer ' }), ''), false);
});

test('device id is a short uuid-like string', () => {
    assert.equal(isValidDeviceId('3f2b9c1e-7a4d-4e2b-9b1a-0c8d7e6f5a4b'), true);
    assert.equal(isValidDeviceId('short'), false);
    assert.equal(isValidDeviceId('a/b/../../c-1234567'), false);   // never a Firestore path
    assert.equal(isValidDeviceId(null), false);
});

test('body keeps the chat fields and forces model and token cap', () => {
    const body = sanitizeChatBody({
        model: 'deepseek-reasoner', max_tokens: 5000, temperature: 0, stream: true,
        messages: [{ role: 'system', content: 'x' }, { role: 'user', content: 'y' }],
        thinking: { type: 'disabled' }, response_format: { type: 'json_object' }, tools: [{}],
    });
    assert.ok(body);
    assert.equal(body.model, MODEL);
    assert.equal(body.max_tokens, MAX_TOKENS_CAP);
    assert.equal(body.stream, false);
    assert.deepEqual(body.thinking, { type: 'disabled' });
    assert.equal('tools' in body, false);
    assert.equal(sanitizeChatBody({ messages: [{ role: 'user', content: 'y' }], max_tokens: 200 })?.max_tokens, 200);
});

test('body without messages is refused', () => {
    assert.equal(sanitizeChatBody({}), null);
    assert.equal(sanitizeChatBody({ messages: [] }), null);
    assert.equal(sanitizeChatBody('nope'), null);
    assert.equal(sanitizeChatBody({ messages: Array(41).fill({ role: 'user', content: 'y' }) }), null);
});

test('quota: per device first, then the total', () => {
    const limits = { perDevice: 300, total: 3000 };
    assert.equal(quotaVerdict({ device: 0, total: 0 }, limits), 'ok');
    assert.equal(quotaVerdict({ device: 299, total: 10 }, limits), 'ok');
    assert.equal(quotaVerdict({ device: 300, total: 10 }, limits), 'device');
    assert.equal(quotaVerdict({ device: 5, total: 3000 }, limits), 'total');
});

// Review Fase 1: the token ships in the APK, so the body must not be a way to burn tokens.
test('message shapes: roles, text length, images', () => {
    const ok = (messages: unknown[]) => sanitizeChatBody({ messages }) !== null;
    const img = (len: number) => ({ type: 'image_url', image_url: { url: 'data:image/jpeg;base64,' + 'A'.repeat(len) } });
    assert.equal(ok([{ role: 'system', content: 'x' }, { role: 'user', content: [{ type: 'text', text: 'y' }, img(1000)] }]), true);
    assert.equal(ok([{ role: 'tool', content: 'x' }]), false);
    assert.equal(ok([{ role: 'user', content: 'x'.repeat(MAX_TEXT + 1) }]), false);
    assert.equal(ok([{ role: 'user', content: [img(MAX_IMAGE + 1)] }]), false);
    assert.equal(ok([{ role: 'user', content: [img(10), img(10)] }]), false);   // one screenshot per call
    assert.equal(ok([{ role: 'user', content: [{ type: 'image_url', image_url: { url: 'https://evil/x.png' } }] }]), false);
    assert.equal(ok([{ role: 'user', content: 42 }]), false);
});

test('a failed upstream call is not billed, so its quota is given back', () => {
    assert.equal(isUpstreamUnbilled(500), true);
    assert.equal(isUpstreamUnbilled(429), true);
    assert.equal(isUpstreamUnbilled(null), true);   // network error
    assert.equal(isUpstreamUnbilled(200), false);
    assert.equal(isUpstreamUnbilled(400), false);
});
