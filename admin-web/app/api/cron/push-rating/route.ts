import { NextResponse } from 'next/server';
import { isCronAuthorized, retryOnce, pushRating } from '@/lib/cron-jobs';
import { wibToday } from '@/lib/auto-push';

// Today's Rating tab → schedule, the same as pressing "Dorong ke Rating". Also part of /api/cron/daily.
export async function GET(request: Request) {
    if (!isCronAuthorized(request)) return NextResponse.json({ error: 'Unauthorized' }, { status: 401 });
    const date = wibToday();
    try {
        const result = await retryOnce('push-rating', () => pushRating(date));
        console.log(`[push-rating] ${date}:`, result);
        return NextResponse.json({ date, ...result });
    } catch (e) {
        console.error('[push-rating] failed:', e);
        return NextResponse.json({ error: 'Push failed' }, { status: 500 });
    }
}
