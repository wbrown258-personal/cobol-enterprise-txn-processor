export function formatCurrency(value: number | null | undefined, currency = 'USD'): string {
  const num = Number(value ?? 0);
  return new Intl.NumberFormat('en-US', {
    style: 'currency',
    currency: currency && currency.trim().length === 3 ? currency.trim() : 'USD',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(num);
}

export function shortId(id: string): string {
  return id.length > 8 ? id.slice(0, 8) : id;
}

export function rcBadgeClass(rc: number): string {
  if (rc === 0) return 'bg-emerald-500/15 text-emerald-300 border-emerald-500/30';
  if (rc <= 4) return 'bg-amber-500/15 text-amber-300 border-amber-500/30';
  return 'bg-rose-500/15 text-rose-300 border-rose-500/30';
}

export function statusBadgeClass(status: string): string {
  const s = (status || '').trim().toUpperCase();
  if (s === 'SUCCESS' || s === 'C' || s === 'A' || s === 'V' || s === 'OK' || s === 'POSTED') {
    return 'bg-emerald-500/15 text-emerald-300 border-emerald-500/30';
  }
  if (s === 'WARNING' || s === 'P' || s === 'WARN' || s === 'W' || s === 'D' || s === 'CREATED') {
    return 'bg-amber-500/15 text-amber-300 border-amber-500/30';
  }
  if (s === 'RUNNING') {
    return 'bg-sky-500/15 text-sky-300 border-sky-500/30';
  }
  return 'bg-rose-500/15 text-rose-300 border-rose-500/30';
}

export function formatTimestamp(iso: string | null | undefined): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' });
}
