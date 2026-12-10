import { NextResponse, type NextRequest } from 'next/server';
import { isAdminAuthorized } from '@/lib/admin-auth';

// v1.14: the admin pages need a password (browser prompt, remembered). /api keeps its own tokens: phones call
// /api/ai/chat, Vercel Cron calls /api/cron.
export function proxy(request: NextRequest) {
    if (isAdminAuthorized(request.headers.get('authorization'), process.env.ADMIN_PASSWORD)) return NextResponse.next();
    return new NextResponse('Butuh password admin.', {
        status: 401,
        headers: { 'WWW-Authenticate': 'Basic realm="Admin App Automation", charset="UTF-8"' },
    });
}

export const config = {
    matcher: ['/((?!api/|_next/static|_next/image|favicon.ico).*)'],
};
