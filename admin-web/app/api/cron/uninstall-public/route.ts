import { NextResponse } from 'next/server';
import { isCronAuthorized, retryOnce, uninstallPublic } from '@/lib/cron-jobs';
import { wibToday } from '@/lib/auto-push';

export const maxDuration = 60;

// Uninstall apps whose Play page went public. `?dryRun=1` only lists them. Also part of /api/cron/daily.
export async function GET(request: Request) {
    if (!isCronAuthorized(request)) return NextResponse.json({ error: 'Unauthorized' }, { status: 401 });
    const date = wibToday();
    const dryRun = new URL(request.url).searchParams.get('dryRun') === '1';
    try {
        const result = await retryOnce('uninstall-public', () => uninstallPublic(date, dryRun));
        console.log(`[uninstall-public] ${date}:`, result);
        return NextResponse.json({ date, ...result });
    } catch (e) {
        console.error('[uninstall-public] failed:', e);
        return NextResponse.json({ error: 'Uninstall failed' }, { status: 500 });
    }
}
