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
        console.log(`[push-rating] ${date}: pushed ${targets.length} of ${scheduled}`);
        return NextResponse.json({ date, pushed: targets.length, alreadyPushed: scheduled - targets.length });
    } catch (e) {
        console.error('[push-rating] failed:', e);
        return NextResponse.json({ error: 'Push failed' }, { status: 500 });
    }
}
