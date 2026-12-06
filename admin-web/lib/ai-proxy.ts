import { timingSafeEqual } from 'node:crypto';

// Pure parts of /api/ai/chat: the Android app's DeepSeek calls go through here so the API key
// stays on the server and every phone has a daily quota (spec Fase 1 §2.3).

export const MODEL = 'deepseek-flash';
export const MAX_TOKENS_CAP = 300;
const MAX_MESSAGES = 40;

export type QuotaVerdict = 'ok' | 'device' | 'total';

export function isAppAuthorized(request: Request, token: string | undefined): boolean {
    if (!token) return false;
    const given = Buffer.from(request.headers.get('authorization') ?? '');
    const expected = Buffer.from(`Bearer ${token}`);
    return given.length === expected.length && timingSafeEqual(given, expected);
}

// Also used as a Firestore field name: letters, digits and dashes only.
export function isValidDeviceId(id: string | null): id is string {
    return !!id && /^[A-Za-z0-9-]{8,64}$/.test(id);
}

/** The chat-completions body to forward, or null when it is not one. Model and token cap are the server's. */
export function sanitizeChatBody(input: unknown): Record<string, unknown> | null {
    if (!input || typeof input !== 'object') return null;
    const b = input as Record<string, unknown>;
    if (!Array.isArray(b.messages) || b.messages.length === 0 || b.messages.length > MAX_MESSAGES) return null;
    const asked = typeof b.max_tokens === 'number' && b.max_tokens > 0 ? b.max_tokens : MAX_TOKENS_CAP;
    const out: Record<string, unknown> = {
        model: MODEL,
        messages: b.messages,
        max_tokens: Math.min(asked, MAX_TOKENS_CAP),
        stream: false,
    };
    if (typeof b.temperature === 'number') out.temperature = b.temperature;
    if (b.thinking && typeof b.thinking === 'object') out.thinking = b.thinking;
    if (b.response_format && typeof b.response_format === 'object') out.response_format = b.response_format;
    return out;
}

export function quotaVerdict(used: { device: number; total: number }, limits: { perDevice: number; total: number }): QuotaVerdict {
    if (used.device >= limits.perDevice) return 'device';
    if (used.total >= limits.total) return 'total';
    return 'ok';
}
