import { initializeApp, getApps } from 'firebase/app';
import { getFirestore, collection, doc, getDocs, getDoc, addDoc, setDoc, updateDoc, deleteDoc, query, where, orderBy, writeBatch, runTransaction, increment, getCountFromServer } from 'firebase/firestore';
import { quotaVerdict, type QuotaVerdict } from './ai-proxy';
import { addDays } from './utils';
import { normalizeReport, type DailyReport } from './reports';
import { tabQuery, inTab, newestFirst, type MasterTab } from './master-tabs';
import firebaseConfig from './firebase-config';

// Initialize Firebase
const app = getApps().length === 0 ? initializeApp(firebaseConfig) : getApps()[0];
const db = getFirestore(app);

// Types
export type TaskType = 'DELETE_APP' | 'RATE_APP' | 'TEST_APP' | 'UPDATE_APP' | 'NOTES';

export interface DailyTask {
    id?: string;
    date: string;
    appName: string;
    packageName: string;
    taskType: TaskType;
    playStoreUrl: string;
    acceptUrl: string;
    credentials?: string; // Login akun "username:password" (opsional, untuk TEST_APP)
    createdAt: number;
}

const COLLECTION_NAME = 'daily_tasks';
const MASTER_APPS_COLLECTION = 'master_apps';

export type MasterAppStatus = 'DRAFT' | 'PUBLISHED' | 'DELETED' | 'ARCHIVED';

// Expanded MasterApp Schema V2
export interface MasterApp {
    id?: string;
    clientName: string;
    platform: string;
    deviceCount: number;
    earning: number;
    credentials?: string;
    appName?: string;
    packageName?: string;
    playStoreUrl?: string;
    acceptUrl?: string;
    rateDate?: string;
    deleteDate?: string;
    status: MasterAppStatus;
    warning?: boolean;
    warningNote?: string;
    createdAt: number;    // Tgl Order — when the record was first input
    publishedAt?: number; // Tgl Published — when the app actually went live
    updatedAt: number;
}


// Get all tasks for a specific date
export async function getTasksByDate(date: string): Promise<DailyTask[]> {
    console.log('Fetching tasks for date:', date);

    // Add timeout to detect slow connections
    const timeoutPromise = new Promise<never>((_, reject) => {
        setTimeout(() => reject(new Error('Firestore request timeout (5s) - check security rules')), 5000);
    });

    try {
        const q = query(
            collection(db, COLLECTION_NAME),
            where('date', '==', date)
        );

        const snapshot = await Promise.race([
            getDocs(q),
            timeoutPromise
        ]);

        console.log('Found', snapshot.docs.length, 'tasks');
        const tasks = snapshot.docs.map(doc => ({ id: doc.id, ...doc.data() } as DailyTask));
        return tasks.sort((a, b) => b.createdAt - a.createdAt);
    } catch (error) {
        console.error('Firestore error:', error);
        throw error;
    }
}

// Get all tasks (with optional date filter)
export async function getAllTasks(date?: string): Promise<DailyTask[]> {
    let q;
    if (date) {
        q = query(collection(db, COLLECTION_NAME), where('date', '==', date), orderBy('createdAt', 'desc'));
    } else {
        q = query(collection(db, COLLECTION_NAME), orderBy('date', 'desc'), orderBy('createdAt', 'desc'));
    }
    const snapshot = await getDocs(q);
    return snapshot.docs.map(doc => ({ id: doc.id, ...doc.data() } as DailyTask));
}

// Get single task by ID
export async function getTaskById(id: string): Promise<DailyTask | null> {
    const docRef = doc(db, COLLECTION_NAME, id);
    const docSnap = await getDoc(docRef);
    if (docSnap.exists()) {
        return { id: docSnap.id, ...docSnap.data() } as DailyTask;
    }
    return null;
}

// Create new task
export async function createTask(task: Omit<DailyTask, 'id' | 'createdAt'>): Promise<string> {
    const docRef = await addDoc(collection(db, COLLECTION_NAME), {
        ...task,
        createdAt: Date.now()
    });
    return docRef.id;
}

// Create a task under a fixed id, so a repeated write (e.g. a retried cron) cannot duplicate it
export async function createTaskWithId(id: string, task: Omit<DailyTask, 'id' | 'createdAt'>): Promise<void> {
    await setDoc(doc(db, COLLECTION_NAME, id), {
        ...task,
        createdAt: Date.now()
    });
}

// Uninstall in one atomic write: the DELETE_APP task (fixed id) + master ARCHIVED, as the uninstall button does
export async function archiveWithDeleteTask(masterId: string, taskId: string, task: Omit<DailyTask, 'id' | 'createdAt'>): Promise<void> {
    const now = Date.now();
    const batch = writeBatch(db);
    batch.set(doc(db, COLLECTION_NAME, taskId), { ...task, createdAt: now });
    batch.update(doc(db, MASTER_APPS_COLLECTION, masterId), { status: 'ARCHIVED', updatedAt: now });
    await batch.commit();
}

// Update task
export async function updateTask(id: string, task: Partial<DailyTask>): Promise<void> {
    const docRef = doc(db, COLLECTION_NAME, id);
    await updateDoc(docRef, task);
}

// Delete task
export async function deleteTask(id: string): Promise<void> {
    const docRef = doc(db, COLLECTION_NAME, id);
    await deleteDoc(docRef);
}

// Group tasks by type
export function groupTasksByType(tasks: DailyTask[]): Record<TaskType, DailyTask[]> {
    return {
        DELETE_APP: tasks.filter(t => t.taskType === 'DELETE_APP'),
        RATE_APP: tasks.filter(t => t.taskType === 'RATE_APP'),
        TEST_APP: tasks.filter(t => t.taskType === 'TEST_APP'),
        UPDATE_APP: tasks.filter(t => t.taskType === 'UPDATE_APP'),
        NOTES: tasks.filter(t => t.taskType === 'NOTES'),
    };
}


// --- Master Apps CRUD ---

export async function getMasterApps(status?: MasterAppStatus): Promise<MasterApp[]> {
    // Always fetch all by createdAt desc; filter client-side to avoid composite index issues
    const q = status && status !== 'ARCHIVED'
        ? query(collection(db, MASTER_APPS_COLLECTION), where('status', '==', status), orderBy('createdAt', 'desc'))
        : query(collection(db, MASTER_APPS_COLLECTION), orderBy('createdAt', 'desc'));

    const timeoutPromise = new Promise<never>((_, reject) => {
        setTimeout(() => reject(new Error('Firestore request timeout (5s)')), 5000);
    });

    try {
        const snapshot = await Promise.race([
            getDocs(q),
            timeoutPromise
        ]);
        const all = snapshot.docs.map(doc => ({ id: doc.id, ...doc.data() } as MasterApp));
        if (status === 'ARCHIVED') {
            // Show only archived
            return all.filter(a => a.status === 'ARCHIVED');
        }
        if (status) {
            // DRAFT / PUBLISHED — already filtered by Firestore query
            return all;
        }
        // No status = ALL view: exclude DELETED, but ARCHIVED still shows (earnings counted)
        // Exception: master list page passes undefined and filters ARCHIVED on its own via tab
        // Earnings page also passes undefined — we exclude only DELETED here
        return all.filter(a => a.status !== 'DELETED');
    } catch (error) {
        console.error('Firestore getMasterApps error:', error);
        throw error;
    }
}

function withTimeout<T>(work: Promise<T>): Promise<T> {
    const timeout = new Promise<never>((_, reject) => {
        setTimeout(() => reject(new Error('Firestore request timeout (5s)')), 5000);
    });
    return Promise.race([work, timeout]);
}

/** Only the apps of one Master tab (see lib/master-tabs.ts), newest first. ALL = active (draft + published). */
export async function getMasterAppsForTab(tab: MasterTab, date: string): Promise<MasterApp[]> {
    const t = tabQuery(tab, date);
    const snapshot = await withTimeout(getDocs(query(collection(db, MASTER_APPS_COLLECTION), where(t.field, t.op, t.value))));
    const apps = snapshot.docs.map(d => ({ id: d.id, ...d.data() } as MasterApp));
    return newestFirst(apps.filter(a => inTab(a, tab, date)));
}

/** Tab counts for the Master page. Status tabs use count(): ±1 read per 1,000 docs instead of reading every app. */
export async function countMasterApps(date: string): Promise<Record<MasterTab, number>> {
    const countStatus = async (status: MasterAppStatus) =>
        (await withTimeout(getCountFromServer(query(collection(db, MASTER_APPS_COLLECTION), where('status', '==', status))))).data().count;
    const [draft, published, archived, rate, del, warning] = await Promise.all([
        countStatus('DRAFT'), countStatus('PUBLISHED'), countStatus('ARCHIVED'),
        getMasterAppsForTab('RATE_TODAY', date), getMasterAppsForTab('DELETE_TODAY', date), getMasterAppsForTab('WARNING', date),
    ]);
    return {
        ALL: draft + published, DRAFT: draft, PUBLISHED: published, ARCHIVED: archived,
        RATE_TODAY: rate.length, DELETE_TODAY: del.length, WARNING: warning.length,
    };
}

/** Earnings: apps ordered (createdAt) in [start, end), DELETED left out like getMasterApps(). No range = all time. */
export async function getMasterAppsCreatedBetween(range: { start: number; end?: number } | null): Promise<MasterApp[]> {
    const filters = range
        ? [where('createdAt', '>=', range.start), ...(range.end !== undefined ? [where('createdAt', '<', range.end)] : [])]
        : [];
    const snapshot = await withTimeout(getDocs(query(collection(db, MASTER_APPS_COLLECTION), ...filters)));
    const apps = snapshot.docs.map(d => ({ id: d.id, ...d.data() } as MasterApp));
    return newestFirst(apps.filter(a => a.status !== 'DELETED'));
}

export async function createMasterApp(app: Omit<MasterApp, 'id' | 'createdAt' | 'updatedAt'>): Promise<string> {
    const now = Date.now();
    const docRef = await addDoc(collection(db, MASTER_APPS_COLLECTION), {
        ...app,
        createdAt: now,
        updatedAt: now,
    });
    return docRef.id;
}

export async function updateMasterApp(id: string, appData: Partial<MasterApp>): Promise<void> {
    const docRef = doc(db, MASTER_APPS_COLLECTION, id);
    await updateDoc(docRef, { ...appData, updatedAt: Date.now() });
}

export interface MasterAppIdentity {
    clientName: string;
    appName: string;
    packageName: string;
    credentials: string;
}

// Edit a master app's identity and carry the change into every daily task of its (old) package,
// so the Android app opens the right package and cascade delete keeps finding the tasks.
// Returns how many tasks were updated. Status and schedule dates are left untouched.
export async function updateMasterAppIdentity(id: string, next: MasterAppIdentity): Promise<number> {
    // Compare against the stored record, not the list row, which may be stale
    const app = await getMasterAppById(id);
    if (!app) throw new Error('Master app tidak ditemukan.');

    const oldPackage = app.packageName || '';
    const packageChanged = next.packageName !== oldPackage;

    if (packageChanged && next.packageName) {
        const snapshot = await getDocs(query(collection(db, MASTER_APPS_COLLECTION), where('packageName', '==', next.packageName)));
        const clash = snapshot.docs
            .map(d => ({ id: d.id, ...d.data() } as MasterApp))
            .find(a => a.id !== id && a.status !== 'DELETED');
        if (clash) {
            throw new Error(`Package ${next.packageName} sudah dipakai master "${clash.appName || clash.clientName}".`);
        }
    }

    const urls = packageChanged && next.packageName
        ? {
            playStoreUrl: `https://play.google.com/store/apps/details?id=${next.packageName}`,
            acceptUrl: `https://play.google.com/apps/testing/${next.packageName}`,
        }
        : {};

    const taskChanges: Partial<DailyTask> = {
        ...(next.appName !== (app.appName || '') && { appName: next.appName }),
        ...(packageChanged && { packageName: next.packageName, ...urls }),
        ...(next.credentials !== (app.credentials || '') && { credentials: next.credentials }),
    };
    let taskCount = 0;
    // Tasks first: if the master write then fails, a retry still finds them under the old package.
    if (oldPackage && Object.keys(taskChanges).length > 0) {
        const snapshot = await getDocs(query(collection(db, COLLECTION_NAME), where('packageName', '==', oldPackage)));
        // Firestore caps a batch at 500 writes
        for (let i = 0; i < snapshot.docs.length; i += 500) {
            const batch = writeBatch(db);
            snapshot.docs.slice(i, i + 500).forEach(d => batch.update(d.ref, taskChanges));
            await batch.commit();
        }
        taskCount = snapshot.docs.length;
    }

    try {
        await updateMasterApp(id, { ...next, ...urls });
    } catch (error) {
        if (taskCount > 0) {
            throw new Error(`${taskCount} task sudah diupdate, tapi data master gagal disimpan. Klik Simpan lagi.`);
        }
        throw error;
    }
    return taskCount;
}

export async function getMasterAppById(id: string): Promise<MasterApp | null> {
    const docRef = doc(db, MASTER_APPS_COLLECTION, id);
    const docSnap = await getDoc(docRef);
    if (docSnap.exists()) {
        return { id: docSnap.id, ...docSnap.data() } as MasterApp;
    }
    return null;
}

export async function deleteMasterAppAndTasks(id: string, packageName?: string): Promise<void> {
    // 1. Delete Master Record
    const docRef = doc(db, MASTER_APPS_COLLECTION, id);
    await deleteDoc(docRef);

    // 2. Cascade delete tasks by packageName if provided
    if (packageName) {
        const q = query(
            collection(db, COLLECTION_NAME),
            where('packageName', '==', packageName)
        );
        const snapshot = await getDocs(q);
        const deletePromises = snapshot.docs.map(doc => deleteDoc(doc.ref));
        await Promise.all(deletePromises);
        console.log(`Cascade deleted ${deletePromises.length} tasks for package ${packageName}`);
    }
}

// Delete all RATE_APP & DELETE_APP tasks from a given date onwards (cleanup auto-created tasks)
export async function deleteFutureRateDeleteTasks(fromDate: string): Promise<number> {
    const allTasks = await getAllTasks();
    const toDelete = allTasks.filter(t =>
        t.date >= fromDate &&
        (t.taskType === 'RATE_APP' || t.taskType === 'DELETE_APP')
    );
    await Promise.all(toDelete.map(t => deleteTask(t.id!)));
    return toDelete.length;
}

// --- Data Migration ---
export async function migrateLegacyData(): Promise<{ migrated: number, skipped: number, updated: number }> {
    const NINETY_DAYS_MS = 90 * 24 * 60 * 60 * 1000;
    const cutoffTime = Date.now() - NINETY_DAYS_MS;

    console.log('Starting Migration. Fetching legacy tasks...');

    // Fetch daily tasks created in the last 90 days. We assume date or createdAt could be used. 
    // We'll just fetch all and filter client side for safety since we might not have a composite index.
    const allTasks = await getAllTasks();
    const recentTasks = allTasks.filter(t => t.createdAt >= cutoffTime && t.taskType !== 'NOTES');

    console.log(`Found ${recentTasks.length} non-note tasks in the last 90 days.`);

    // Deduplicate by package name
    const uniquePackages = new Map<string, DailyTask>();
    for (const task of recentTasks) {
        if (task.packageName && !uniquePackages.has(task.packageName)) {
            uniquePackages.set(task.packageName, task);
        }
    }

    console.log(`Found ${uniquePackages.size} unique packages.`);

    // Fetch existing Master Apps to avoid duplicates or update their dates
    const existingMasterApps = await getMasterApps();
    const existingPackages = new Map<string, MasterApp>();
    for (const app of existingMasterApps) {
        if (app.packageName) {
            existingPackages.set(app.packageName, app);
        }
    }

    let migratedCount = 0;
    let skippedCount = 0;
    let updatedCount = 0;

    for (const [packageName, task] of uniquePackages.entries()) {
        const packageTasks = recentTasks.filter(t => t.packageName === packageName);

        // Find specific schedule tasks to extract dates
        const testTask = packageTasks.find(t => t.taskType === 'TEST_APP');
        const rateTask = packageTasks.find(t => t.taskType === 'RATE_APP');
        const deleteTask = packageTasks.find(t => t.taskType === 'DELETE_APP');

        let rateDate = rateTask?.date;
        let deleteDate = deleteTask?.date;

        // Auto-infer missing dates based strictly on the TEST_APP (input) date
        if ((!rateDate || !deleteDate) && testTask?.date) {
            if (!rateDate) {
                rateDate = addDays(testTask.date, 12);
            }
            if (!deleteDate) {
                deleteDate = addDays(testTask.date, 19);
            }
        }

        if (existingPackages.has(packageName)) {
            const existingApp = existingPackages.get(packageName)!;
            // Update the existing master app if it's missing dates that we found
            if ((rateDate && existingApp.rateDate !== rateDate) || (deleteDate && existingApp.deleteDate !== deleteDate)) {
                await updateMasterApp(existingApp.id!, {
                    ...(rateDate && { rateDate }),
                    ...(deleteDate && { deleteDate })
                });
                updatedCount++;
            } else {
                skippedCount++;
            }
            continue;
        }

        // Migrate to MasterApp format
        await createMasterApp({
            clientName: 'Legacy Client', // Default
            platform: 'Unknown',        // Default
            deviceCount: 0,             // Default
            earning: 0,                 // Default
            appName: task.appName,
            packageName: task.packageName,
            playStoreUrl: task.playStoreUrl,
            acceptUrl: task.acceptUrl,
            status: 'PUBLISHED',        // Legacy tasks are considered active/published
            ...(rateDate && { rateDate }),
            ...(deleteDate && { deleteDate })
        });
        migratedCount++;
    }

    console.log(`Migration complete. Migrated: ${migratedCount}, Updated: ${updatedCount}, Skipped: ${skippedCount}`);
    return { migrated: migratedCount, skipped: skippedCount, updated: updatedCount };
}

// --- Operational Costs ---

const OPERATIONAL_COSTS_COLLECTION = 'operational_costs';

export interface OperationalCost {
    id?: string;
    name: string;
    amount: number;
    month: string; // YYYY-MM format
    createdAt: number;
}

export async function getOperationalCosts(month: string): Promise<OperationalCost[]> {
    const q = query(
        collection(db, OPERATIONAL_COSTS_COLLECTION),
        where('month', '==', month),
        orderBy('createdAt', 'asc')
    );
    const snapshot = await getDocs(q);
    return snapshot.docs.map(d => ({ id: d.id, ...d.data() } as OperationalCost));
}

export async function addOperationalCost(data: Omit<OperationalCost, 'id'>): Promise<string> {
    const ref = await addDoc(collection(db, OPERATIONAL_COSTS_COLLECTION), data);
    return ref.id;
}

export async function deleteOperationalCost(id: string): Promise<void> {
    await deleteDoc(doc(db, OPERATIONAL_COSTS_COLLECTION, id));
}

// ============ AI PROXY USAGE ============
// Per phone per WIB day: ai_usage/{date}_{device} = { date, device, count }, changed in a transaction that
// only that phone touches. All phones: ai_usage/{date} = { total }, read then incremented without a
// transaction — a soft cap (a race costs a few calls) that never makes phones contend on one lock.

const AI_USAGE_COLLECTION = 'ai_usage';

// v1.14: the day total is read from Firestore at most once a minute per server instance (it was 1 read per AI call);
// calls in between add their own count. A soft cap anyway: other instances' calls show up within a minute.
const TOTAL_TTL_MS = 60_000;
let totalCache: { date: string; total: number; at: number } | null = null;

async function dayTotal(date: string): Promise<number> {
    const now = Date.now();
    if (totalCache && totalCache.date === date && now - totalCache.at < TOTAL_TTL_MS) return totalCache.total;
    const snap = await getDoc(doc(db, AI_USAGE_COLLECTION, date));
    const total = snap.exists() ? (snap.data().total as number | undefined) ?? 0 : 0;
    totalCache = { date, total, at: now };
    return total;
}

/** Counts one AI call for [deviceId] on [date] when the quota allows it; the verdict says which limit was hit. */
export async function reserveAiCall(date: string, deviceId: string, limits: { perDevice: number; total: number }): Promise<QuotaVerdict> {
    const totalRef = doc(db, AI_USAGE_COLLECTION, date);
    const total = await dayTotal(date);
    const ref = doc(db, AI_USAGE_COLLECTION, `${date}_${deviceId}`);
    const verdict = await runTransaction(db, async tx => {
        const snap = await tx.get(ref);
        const device = snap.exists() ? (snap.data().count as number | undefined) ?? 0 : 0;
        const v = quotaVerdict({ device, total }, limits);
        if (v === 'ok') tx.set(ref, { date, device: deviceId, count: device + 1, updatedAt: Date.now() });
        return v;
    });
    if (verdict === 'ok') {
        await setDoc(totalRef, { total: increment(1), updatedAt: Date.now() }, { merge: true });
        if (totalCache?.date === date) totalCache.total += 1;
    }
    return verdict;
}

/** Gives back a call DeepSeek did not bill (error, its own rate limit, network). */
export async function refundAiCall(date: string, deviceId: string): Promise<void> {
    await Promise.all([
        updateDoc(doc(db, AI_USAGE_COLLECTION, `${date}_${deviceId}`), { count: increment(-1), updatedAt: Date.now() }),
        updateDoc(doc(db, AI_USAGE_COLLECTION, date), { total: increment(-1), updatedAt: Date.now() }),
    ]);
}

// Fase 3 P3: what each tester phone reported for [date] (one document per phone per day, written by the app).
export async function getReportsByDate(date: string): Promise<DailyReport[]> {
    const snapshot = await getDocs(query(collection(db, 'daily_reports'), where('date', '==', date)));
    return snapshot.docs.map(d => normalizeReport(d.data())).filter((r): r is DailyReport => r !== null);
}
