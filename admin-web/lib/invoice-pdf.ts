import type { jsPDF as JsPDF } from 'jspdf';

// Profit-share invoice (A4). Layout inspired by a clean "white paper" invoice:
// wordmark + big INVOICE title, two-column parties, table framed by accent rules,
// right-aligned summary and a tinted band at the bottom of the last page.

export interface InvoiceCost {
    name: string;
    amount: number;
}

export interface InvoiceData {
    recipientName: string;
    recipientNickname: string;
    period: string; // YYYY-MM
    periodLabel: string;
    gross: number;
    totalOps: number;
    net: number;
    share: number;
    opsList: InvoiceCost[];
    issuedAt?: Date;
}

/** Base64-encoded static TTFs; when absent the PDF falls back to Helvetica. */
export interface InvoiceFonts {
    regular: string;
    semibold: string;
    bold: string;
}

export function formatRp(amount: number): string {
    return `Rp ${amount.toLocaleString('id-ID')}`;
}

export function generateInvoiceNumber(name: string, period: string): string {
    const initials = name.split(' ').map(w => w[0]).join('').toUpperCase().slice(0, 3);
    const periodClean = period.replace('-', '');
    return `INV-${periodClean}-${initials}`;
}

const FONT_FILES = {
    regular: 'Montserrat-Regular.ttf',
    semibold: 'Montserrat-SemiBold.ttf',
    bold: 'Montserrat-Bold.ttf',
} as const;

function toBase64(buf: ArrayBuffer): string {
    const bytes = new Uint8Array(buf);
    let bin = '';
    for (let i = 0; i < bytes.length; i += 0x8000) {
        bin += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
    }
    return btoa(bin);
}

/** Loads the invoice fonts from /public/fonts. Returns undefined on failure (Helvetica fallback). */
export async function loadInvoiceFonts(): Promise<InvoiceFonts | undefined> {
    try {
        const [regular, semibold, bold] = await Promise.all(
            Object.values(FONT_FILES).map(async (file) => {
                const res = await fetch(`/fonts/${file}`);
                if (!res.ok) throw new Error(`${file}: ${res.status}`);
                return toBase64(await res.arrayBuffer());
            }),
        );
        return { regular, semibold, bold };
    } catch (e) {
        console.error('Invoice fonts unavailable, using Helvetica', e);
        return undefined;
    }
}

type RGB = [number, number, number];
type Weight = 'regular' | 'semibold' | 'bold';

// ── Palette (contrast on white noted) ────────────────────────
const ACCENT: RGB = [15, 122, 79];   // #0F7A4F  ≈ 5.6:1
const INK: RGB = [22, 33, 28];       // #16211C  ≈ 16:1
const MUTED: RGB = [95, 107, 101];   // #5F6B65  ≈ 5.5:1
const MINUS: RGB = [180, 55, 43];    // #B4372B  ≈ 6.0:1, cost amounts only
const RULE: RGB = [220, 227, 223];   // #DCE3DF  hairlines
const BAND: RGB = [234, 244, 238];   // #EAF4EE  bottom band (MUTED on it ≈ 5.0:1)

// ── Geometry (mm) ────────────────────────────────────────────
const PAGE_W = 210;
const PAGE_H = 297;
const M = 20;
const R = PAGE_W - M;
const COL2 = M + 98;           // second column (parties, summary)
const NUM_X = M;               // row number
const DESC_X = M + 12;         // description
const DESC_MAX_W = R - 48 - DESC_X;
const ROW_H = 11;
const HEAD_H = 9.5;            // table head between the two accent rules
const BODY_BOTTOM = PAGE_H - 18; // usable bottom on pages without the band
const BAND_H = 36;
const CLOSING_H = 50;          // closing rule + summary/signatures
const FIRST_TABLE_Y = 98;
const CONT_TABLE_Y = 34;

/**
 * Splits `n` rows over pages so that the closing block (summary + signatures) and the
 * bottom band fit on the last page. When the closing block has to move to a new page,
 * the last rows travel with it so it never stands alone.
 */
export function planInvoicePages(n: number): number[] {
    const tableTop = (p: number) => (p === 0 ? FIRST_TABLE_Y : CONT_TABLE_Y) + HEAD_H + 4;
    const cap = (p: number) => Math.floor((BODY_BOTTOM - tableTop(p)) / ROW_H);
    const capWithClosing = (p: number) =>
        Math.max(0, Math.floor((PAGE_H - BAND_H - 6 - CLOSING_H - tableTop(p)) / ROW_H));

    const pages: number[] = [];
    let remaining = n;
    for (let p = 0; ; p++) {
        if (remaining <= capWithClosing(p)) {
            pages.push(remaining);
            return pages;
        }
        if (remaining <= cap(p)) {
            // Rows fit but the closing block does not: carry up to 2 rows to the next page.
            const carry = Math.min(2, remaining - 1);
            pages.push(remaining - carry);
            pages.push(carry);
            return pages;
        }
        pages.push(cap(p));
        remaining -= cap(p);
    }
}

export function buildInvoicePdf(JsPDFCtor: typeof JsPDF, data: InvoiceData, fonts?: InvoiceFonts): JsPDF {
    const doc = new JsPDFCtor({ orientation: 'portrait', unit: 'mm', format: 'a4' });

    const family = fonts ? 'Montserrat' : 'helvetica';
    if (fonts) {
        (Object.keys(FONT_FILES) as Weight[]).forEach((w) => {
            doc.addFileToVFS(FONT_FILES[w], fonts[w]);
            doc.addFont(FONT_FILES[w], 'Montserrat', w === 'regular' ? 'normal' : w);
        });
    }
    const style = (w: Weight) => (fonts ? (w === 'regular' ? 'normal' : w) : w === 'regular' ? 'normal' : 'bold');

    const font = (w: Weight, size: number, color: RGB = INK) => {
        doc.setFont(family, style(w));
        doc.setFontSize(size);
        doc.setTextColor(...color);
    };
    // Truncate with an ellipsis so text never spills out of its column (uses current font).
    const clip = (text: string, maxW: number) => {
        if (doc.getTextWidth(text) <= maxW) return text;
        let t = text;
        while (t.length > 1 && doc.getTextWidth(t + '…') > maxW) t = t.slice(0, -1);
        return t.trimEnd() + '…';
    };
    const rule = (x1: number, x2: number, y: number, color: RGB, w: number) => {
        doc.setDrawColor(...color);
        doc.setLineWidth(w);
        doc.line(x1, y, x2, y);
    };

    const invoiceNo = generateInvoiceNumber(data.recipientName, data.period);
    const dateStr = (data.issuedAt ?? new Date()).toLocaleDateString('id-ID', {
        day: 'numeric', month: 'long', year: 'numeric',
    });

    // ── Page 1 header ────────────────────────────────────────
    const drawFirstHeader = () => {
        font('bold', 16);
        doc.text('Border Tech', M, 27);
        font('bold', 16, ACCENT);
        doc.text('Indonesia.', M, 33.5);
        font('regular', 7, MUTED);
        doc.text('Manajemen aplikasi & penghasilan', M, 38.5);

        font('bold', 30);
        doc.text('INVOICE', R, 31, { align: 'right' });
        font('semibold', 9.5);
        doc.text(dateStr, R, 38.5, { align: 'right' });

        // Parties
        font('semibold', 8.5);
        doc.text('Diterbitkan oleh', M, 54);
        doc.text('Kepada :', COL2, 54);
        font('regular', 8.5, MUTED);
        doc.text('PT Border Tech Indonesia', M, 59.5);
        doc.text('borderpedia.id', M, 64.5);
        font('semibold', 9);
        doc.text(clip(data.recipientName, R - COL2), COL2, 59.5);
        font('regular', 8.5, MUTED);
        doc.text(clip(`${data.recipientNickname}  ·  Staf`, R - COL2), COL2, 64.5);

        // Number + total
        font('semibold', 9.5);
        doc.text('Nomor Invoice', M, 78);
        doc.text('Total Diterima :', COL2, 78);
        font('semibold', 10, ACCENT);
        doc.text(invoiceNo, M, 84);
        font('regular', 8.5, MUTED);
        doc.text(clip(`Periode ${data.periodLabel}`, COL2 - M - 6), M, 89.5);
        font('bold', 18);
        doc.text(clip(formatRp(data.share), R - COL2), COL2, 86);
    };

    // ── Continuation header ──────────────────────────────────
    const drawContHeader = () => {
        font('bold', 10.5);
        doc.text('Border Tech', M, 21);
        const w = doc.getTextWidth('Border Tech ');
        font('bold', 10.5, ACCENT);
        doc.text('Indonesia.', M + w, 21);

        font('regular', 8.5, MUTED);
        doc.text(invoiceNo, R, 21, { align: 'right' });
        const noW = doc.getTextWidth(invoiceNo);
        font('bold', 10.5);
        doc.text('INVOICE', R - noW - 3, 21, { align: 'right' });
        rule(M, R, 26, RULE, 0.25);
    };

    let y = 0;

    const drawTableHead = (continued: boolean) => {
        rule(M, R, y, ACCENT, 0.4);
        font('semibold', 8, ACCENT);
        doc.text('NO', NUM_X, y + 6.2);
        doc.text(continued ? 'KETERANGAN (LANJUTAN)' : 'KETERANGAN', DESC_X, y + 6.2);
        doc.text('JUMLAH', R, y + 6.2, { align: 'right' });
        rule(M, R, y + HEAD_H, ACCENT, 0.4);
        y += HEAD_H + 4;
    };

    // ── Rows ─────────────────────────────────────────────────
    interface Row { title: string; sub: string; amount: string; minus: boolean }
    const costs = data.opsList.length > 0
        ? data.opsList
        : data.totalOps > 0 ? [{ name: 'Biaya Operasional', amount: data.totalOps }] : [];
    const rows: Row[] = [
        { title: 'Pendapatan Kotor (Bruto)', sub: `Total pendapatan aplikasi · ${data.periodLabel}`, amount: formatRp(data.gross), minus: false },
        ...costs.map((c) => ({ title: c.name, sub: 'Biaya operasional', amount: `– ${formatRp(c.amount)}`, minus: true })),
    ];

    const drawRow = (row: Row, index: number) => {
        font('semibold', 8.5, MUTED);
        doc.text(String(index + 1).padStart(2, '0'), NUM_X, y + 4);
        font('semibold', 9.5);
        doc.text(clip(row.title, DESC_MAX_W), DESC_X, y + 4);
        font('regular', 7.5, MUTED);
        doc.text(clip(row.sub, DESC_MAX_W), DESC_X, y + 8.2);
        font('semibold', 9.5, row.minus ? MINUS : INK);
        doc.text(row.amount, R, y + 4, { align: 'right' });
        y += ROW_H;
    };

    // ── Closing: summary (right) + signatures (left) ─────────
    const drawClosing = (afterTable: boolean) => {
        if (afterTable) rule(M, R, y + 0.5, ACCENT, 0.4);
        y += afterTable ? 9 : 0;
        const top = y;

        const line = (label: string, value: string, color: RGB = INK) => {
            font('semibold', 8, INK);
            doc.text(label, COL2, y);
            font('semibold', 9, color);
            doc.text(value, R, y, { align: 'right' });
            y += 7;
        };
        line('PENDAPATAN KOTOR', formatRp(data.gross));
        line('BIAYA OPERASIONAL', `– ${formatRp(data.totalOps)}`, MINUS);
        line('PENDAPATAN BERSIH', formatRp(data.net));
        line('BAGI HASIL (1/3)', formatRp(data.share));
        rule(COL2, R, y - 3, RULE, 0.25);
        y += 4;
        font('bold', 9.5);
        doc.text('TOTAL DITERIMA', COL2, y);
        font('bold', 13, ACCENT);
        doc.text(formatRp(data.share), R, y + 0.3, { align: 'right' });

        // Signatures in the free space left of the summary
        const colW = (COL2 - 8 - M) / 3;
        const sig = (label: string, name: string, i: number) => {
            const x = M + i * colW;
            font('regular', 7.5, MUTED);
            doc.text(label, x, top);
            rule(x, x + colW - 6, top + 22, MUTED, 0.25);
            font('semibold', 8.5);
            doc.text(clip(name, colW - 6), x, top + 27);
        };
        sig('Dibuat oleh,', 'Bos Nur', 0);
        sig('Disetujui oleh,', 'Bos Nur', 1);
        sig('Diterima oleh,', data.recipientNickname, 2);
    };

    const drawBand = () => {
        const top = PAGE_H - BAND_H;
        doc.setFillColor(...BAND);
        doc.rect(0, top, PAGE_W, BAND_H, 'F');
        const colW = COL2 - M - 10;
        font('semibold', 8.5, ACCENT);
        doc.text('Dasar Perhitungan', M, top + 10);
        doc.text('Catatan', COL2, top + 10);
        font('regular', 7.5, INK);
        doc.text(doc.splitTextToSize(
            `Bagi hasil bulanan sebesar 1/3 dari pendapatan bersih, yaitu pendapatan kotor dikurangi biaya operasional periode ${data.periodLabel}.`,
            colW,
        ), M, top + 15.5, { lineHeightFactor: 1.45 });
        doc.text(doc.splitTextToSize(
            `Dokumen dibuat otomatis oleh sistem pada ${dateStr}. Simpan sebagai bukti penerimaan bagi hasil.`,
            R - COL2,
        ), COL2, top + 15.5, { lineHeightFactor: 1.45 });
    };

    // ── Render pages ─────────────────────────────────────────
    const plan = planInvoicePages(rows.length);
    let next = 0;
    plan.forEach((count, p) => {
        const isLast = p === plan.length - 1;
        if (p > 0) doc.addPage();
        if (p === 0) drawFirstHeader(); else drawContHeader();
        y = p === 0 ? FIRST_TABLE_Y : CONT_TABLE_Y;
        if (count > 0) {
            drawTableHead(p > 0);
            for (let i = 0; i < count; i++, next++) drawRow(rows[next], next);
        }
        if (isLast) {
            drawClosing(count > 0);
            drawBand();
        }
    });

    // ── Page footer ──────────────────────────────────────────
    const pageCount = doc.getNumberOfPages();
    for (let p = 1; p <= pageCount; p++) {
        doc.setPage(p);
        const last = p === pageCount;
        const fy = PAGE_H - (last ? 6 : 10);
        font('regular', 7, MUTED);
        doc.text(invoiceNo, M, fy);
        doc.text(last ? `Halaman ${p} / ${pageCount}` : `Halaman ${p} / ${pageCount}  ·  bersambung`, R, fy, { align: 'right' });
    }

    return doc;
}
