import { NextResponse } from 'next/server';
import { isCronAuthorized, retryOnce, pushRating, uninstallPublic } from '@/lib/cron-jobs';
import { wibToday } from '@/lib/auto-push';

export const maxDuration = 60;

// Vercel Cron (see vercel.json), ±14.00 WIB: push today's ratings first, then uninstall apps gone public.
// Each step runs even if the other fails.
export async function GET(request: Request) {
    if (!isCronAuthorized(request)) return NextResponse.json({ error: 'Unauthorized' }, { status: 401 });
    const date = wibToday();
    const run = async <T,>(label: string, job: () => Promise<T>) => {
        try {
            const result = await job();
            console.log(`[${label}] ${date}:`, result);
            return result;
        } catch (e) {
            console.error(`[${label}] failed:`, e);
            return { error: `${label} failed` };
        }
    };
    const rating = await run('push-rating', () => retryOnce('push-rating', () => pushRating(date)));
    const uninstall = await run('uninstall-public', () => uninstallPublic(date, false));
    const failed = 'error' in rating || 'error' in uninstall;
    return NextResponse.json({ date, rating, uninstall }, { status: failed ? 500 : 200 });
}
