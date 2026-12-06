import { getMasterApps, getTasksByDate, createTaskWithId, updateMasterApp, type MasterApp } from './firestore';
import { pickRatingToPush, decideUninstall, type PlayCheck } from './auto-push';

// Server-side jobs behind /api/cron/*. Both are safe to run twice: task ids are fixed per date.

export function isCronAuthorized(request: Request): boolean {
    const secret = process.env.CRON_SECRET;
    return !!secret && request.headers.get('authorization') === `Bearer ${secret}`;
}

// Vercel doesn't retry a failed cron; a cold Firestore connection can hit the 5s timeout.
export async function retryOnce<T>(label: string, job: () => Promise<T>): Promise<T> {
    try {
        return await job();
    } catch (e) {
        console.warn(`[${label}] first attempt failed, retrying:`, e);
        return job();
    }
}

const taskFields = (app: MasterApp) => ({
    appName: app.appName || app.clientName || 'Unknown',
    packageName: app.packageName || '',
    playStoreUrl: app.playStoreUrl || '',
    acceptUrl: app.acceptUrl || '',
});

// "Dorong ke Rating" for today's Rating tab.
export async function pushRating(date: string) {
    const [apps, tasks] = await Promise.all([getMasterApps(), getTasksByDate(date)]);
    const targets = pickRatingToPush(apps, tasks, date);
    await Promise.all(targets.map(app =>
        createTaskWithId(`rate-${date}-${app.id}`, { date, ...taskFields(app), taskType: 'RATE_APP' })
    ));
    const scheduled = apps.filter(a => a.rateDate === date && a.status !== 'ARCHIVED').length;
    return { pushed: targets.length, alreadyPushed: scheduled - targets.length };
}

const CHECK_WORKERS = 8;

async function checkPlayPage(app: MasterApp): Promise<PlayCheck> {
    const url = `https://play.google.com/store/apps/details?id=${app.packageName}`;
    try {
        const res = await fetch(url, {
            headers: { 'User-Agent': 'link-checker/1.0' },
            signal: AbortSignal.timeout(10_000),
        });
        return { app, status: res.status, finalUrl: res.url, body: res.status === 200 ? await res.text() : '' };
    } catch {
        return { app, status: -1, finalUrl: url, body: '' };
    }
}

// link_checker.py on the "Copy URL Play Store" list, then uninstall every app whose Play page is public.
export async function uninstallPublic(date: string, dryRun: boolean) {
    const apps = (await getMasterApps()).filter(a => a.status !== 'ARCHIVED' && a.packageName);
    const checks: PlayCheck[] = [];
    let next = 0;
    await Promise.all(Array.from({ length: CHECK_WORKERS }, async () => {
        while (next < apps.length) checks.push(await checkPlayPage(apps[next++]));
    }));

    const { targets, abort } = decideUninstall(checks);
    const summary = {
        checked: checks.length,
        notFound: checks.filter(c => c.status === 404).length,
        failed: checks.filter(c => c.status !== 200 && c.status !== 404).map(c => `${c.app.packageName} (${c.status})`),
        public: targets.map(a => a.packageName!).sort(),
        abort: abort ?? null,
        dryRun,
    };
    if (abort || dryRun) return { ...summary, uninstalled: 0 };

    for (const app of targets) {
        await createTaskWithId(`delete-${date}-${app.id}`, { date, ...taskFields(app), taskType: 'DELETE_APP' });
        await updateMasterApp(app.id!, { status: 'ARCHIVED' });
    }
    return { ...summary, uninstalled: targets.length };
}
