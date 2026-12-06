import { NextResponse } from 'next/server';
import { isAppAuthorized, isValidDeviceId, sanitizeChatBody } from '@/lib/ai-proxy';
import { reserveAiCall } from '@/lib/firestore';
import { wibToday } from '@/lib/auto-push';

export const maxDuration = 60;

const DEEPSEEK_URL = 'https://api.deepseek.com/chat/completions';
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
    const body = sanitizeChatBody(await request.json().catch(() => null));
    if (!body) return NextResponse.json({ error: 'body' }, { status: 400 });
    const key = process.env.DEEPSEEK_API_KEY;
    if (!key) return NextResponse.json({ error: 'not configured' }, { status: 503 });

    const verdict = await reserveAiCall(wibToday(), deviceId, {
        perDevice: limit('AI_DAILY_PER_DEVICE', 300),
        total: limit('AI_DAILY_TOTAL', 3000),
    });
    if (verdict !== 'ok') return NextResponse.json({ error: 'quota', scope: verdict }, { status: 429 });

    try {
        const upstream = await fetch(DEEPSEEK_URL, {
            method: 'POST',
            headers: { 'content-type': 'application/json', authorization: `Bearer ${key}` },
            body: JSON.stringify(body),
            signal: AbortSignal.timeout(40_000),
        });
        // A DeepSeek 429 (their rate limit) must not look like our quota to the app.
        const status = upstream.status === 429 ? 503 : upstream.status;
        return new Response(await upstream.text(), { status, headers: { 'content-type': 'application/json' } });
    } catch (e) {
        console.error('[ai-proxy] upstream failed:', e);
        return NextResponse.json({ error: 'upstream' }, { status: 502 });
    }
}
