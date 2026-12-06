import { NextResponse } from 'next/server';
import { getMasterApps, getTasksByDate, createTaskWithId } from '@/lib/firestore';
import { wibToday, pickRatingToPush } from '@/lib/auto-push';

// Vercel Cron (see vercel.json): pushes today's Rating tab to the daily schedule,
// the same as pressing "Dorong ke Rating".
export async function GET(request: Request) {
    const secret = process.env.CRON_SECRET;
    if (!secret || request.headers.get('authorization') !== `Bearer ${secret}`) {
        return NextResponse.json({ error: 'Unauthorized' }, { status: 401 });
    }

    const date = wibToday();
    try {
        const result = await pushRating(date).catch(e => {
            // Vercel doesn't retry a failed cron; a cold Firestore connection can hit the 5s timeout.
            console.warn('[push-rating] first attempt failed, retrying:', e);
            return pushRating(date);
        });
        console.log(`[push-rating] ${date}: pushed ${result.pushed}, already pushed ${result.alreadyPushed}`);
        return NextResponse.json({ date, ...result });
    } catch (e) {
        console.error('[push-rating] failed:', e);
        return NextResponse.json({ error: 'Push failed' }, { status: 500 });
    }
}

// Safe to run twice: already-pushed apps are skipped and ids are fixed per date.
async function pushRating(date: string) {
    const [apps, tasks] = await Promise.all([getMasterApps(), getTasksByDate(date)]);
    const targets = pickRatingToPush(apps, tasks, date);
    await Promise.all(targets.map(app =>
        createTaskWithId(`rate-${date}-${app.id}`, {
            date,
            appName: app.appName || app.clientName || 'Unknown',
            packageName: app.packageName || '',
            playStoreUrl: app.playStoreUrl || '',
            acceptUrl: app.acceptUrl || '',
            taskType: 'RATE_APP',
        })
    ));
    const scheduled = apps.filter(a => a.rateDate === date && a.status !== 'ARCHIVED').length;
    return { pushed: targets.length, alreadyPushed: scheduled - targets.length };
}
