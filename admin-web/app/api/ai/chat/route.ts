import { NextResponse } from 'next/server';
import { isAppAuthorized, isValidDeviceId, sanitizeChatBody, isUpstreamUnbilled, MAX_BODY } from '@/lib/ai-proxy';
import { reserveAiCall, refundAiCall } from '@/lib/firestore';
import { wibToday } from '@/lib/auto-push';

export const maxDuration = 60;

const DEEPSEEK_URL = 'https://api.deepseek.com/chat/completions';
// Shorter than the app's read timeout (30 s), so the phone never gives up and retries a call we still pay for.
const UPSTREAM_TIMEOUT_MS = 20_000;
const limit = (name: string, fallback: number) => {
    const n = Number(process.env[name]);
    return Number.isFinite(n) && n > 0 ? n : fallback;
};

// The Android app's screen agent calls DeepSeek through here (spec Fase 1 §2.3): the key stays on the
// server and every phone gets a daily quota. The reply is passed through unchanged (usage included).
export async function POST(request: Request) {
    if (!isAppAuthorized(request, process.env.APP_PROXY_TOKEN)) return NextResponse.json({ error: 'unauthorized' }, { status: 401 });
    const deviceId = request.headers.get('x-device-id');
    if (!isValidDeviceId(deviceId)) return NextResponse.json({ error: 'device' }, { status: 400 });
    const raw = await request.text();
    if (raw.length > MAX_BODY) return NextResponse.json({ error: 'too large' }, { status: 413 });
    let parsed: unknown = null;
    try { parsed = JSON.parse(raw); } catch { /* answered as a bad body below */ }
    const body = sanitizeChatBody(parsed);
    if (!body) return NextResponse.json({ error: 'body' }, { status: 400 });
    const key = process.env.DEEPSEEK_API_KEY;
    if (!key) return NextResponse.json({ error: 'not configured' }, { status: 503 });

    const date = wibToday();
    let verdict;
    try {
        verdict = await reserveAiCall(date, deviceId, {
            perDevice: limit('AI_DAILY_PER_DEVICE', 300),
            total: limit('AI_DAILY_TOTAL', 3000),
        });
    } catch (e) {
        console.error('[ai-proxy] quota check failed:', e);
        return NextResponse.json({ error: 'quota check' }, { status: 503 });
    }
    if (verdict !== 'ok') return NextResponse.json({ error: 'quota', scope: verdict }, { status: 429 });

    let status: number | null = null;
    try {
        const upstream = await fetch(DEEPSEEK_URL, {
            method: 'POST',
            headers: { 'content-type': 'application/json', authorization: `Bearer ${key}` },
            body: JSON.stringify(body),
            signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS),
        });
        status = upstream.status;
        const text = await upstream.text();
        // A DeepSeek 429 (their rate limit) must not look like our quota to the app.
        return new Response(text, { status: status === 429 ? 503 : status, headers: { 'content-type': 'application/json' } });
    } catch (e) {
        console.error('[ai-proxy] upstream failed:', e);
        return NextResponse.json({ error: 'upstream' }, { status: 502 });
    } finally {
        if (isUpstreamUnbilled(status)) await refundAiCall(date, deviceId).catch(e => console.error('[ai-proxy] refund failed:', e));
    }
}
