import { useState } from 'react';
import { Check, Copy, Download } from 'lucide-react';

interface ReportsViewProps {
  reports: Record<string, string>;
}

const REPORT_META: Record<string, { filename: string; title: string }> = {
  TXNVAL00: { filename: 'validation-errors.rpt', title: 'Validation Errors Report' },
  RECON00: { filename: 'reconciliation.rpt', title: 'End-of-Day Reconciliation Report' },
  REGRPT00: { filename: 'regulatory-reports.rpt', title: 'Basel III & BSA Regulatory Report' },
  AUDIT00: { filename: 'audit-integrity.rpt', title: 'Audit Integrity Verification Report' },
};

export function ReportsView({ reports }: ReportsViewProps) {
  const keys = Object.keys(REPORT_META).filter((k) => reports[k]);
  const [selected, setSelected] = useState<string>(keys[0] || 'RECON00');
  const [copied, setCopied] = useState(false);

  const activeKey = reports[selected] ? selected : keys[0];
  const content = activeKey ? reports[activeKey] : '';
  const meta = activeKey ? REPORT_META[activeKey] : null;

  async function handleCopy() {
    if (!content) return;
    await navigator.clipboard.writeText(content);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  }

  function handleDownload() {
    if (!content || !meta) return;
    const blob = new Blob([content], { type: 'text/plain;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = meta.filename;
    a.click();
    URL.revokeObjectURL(url);
  }

  if (keys.length === 0) {
    return (
      <div className="p-6">
        <div className="rounded-xl border border-white/[0.07] bg-surface p-12 text-center text-sm text-slate-500">
          Run the 6-stage pipeline to generate COBOL-parity reports.
        </div>
      </div>
    );
  }

  return (
    <div className="space-y-4 p-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap rounded-lg border border-white/[0.08] bg-surface p-0.5">
          {keys.map((k) => (
            <button
              key={k}
              onClick={() => setSelected(k)}
              className={`rounded-md px-3 py-1.5 font-mono text-xs transition ${
                activeKey === k
                  ? 'bg-sky-500/20 text-sky-300'
                  : 'text-slate-400 hover:text-slate-200'
              }`}
            >
              {REPORT_META[k]?.filename || k}
            </button>
          ))}
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={handleCopy}
            className="inline-flex items-center gap-1.5 rounded-lg border border-white/[0.1] bg-surface px-3 py-1.5 text-xs font-medium text-slate-200 hover:bg-elevated"
          >
            {copied ? <Check className="h-3.5 w-3.5 text-emerald-400" /> : <Copy className="h-3.5 w-3.5" />}
            {copied ? 'Copied' : 'Copy'}
          </button>
          <button
            onClick={handleDownload}
            className="inline-flex items-center gap-1.5 rounded-lg border border-white/[0.1] bg-surface px-3 py-1.5 text-xs font-medium text-slate-200 hover:bg-elevated"
          >
            <Download className="h-3.5 w-3.5" />
            Download .rpt
          </button>
        </div>
      </div>

      <div className="overflow-hidden rounded-xl border border-white/[0.07] bg-[#06080D]">
        <div className="flex items-center justify-between border-b border-white/[0.07] bg-panel px-4 py-2.5">
          <span className="text-xs font-semibold text-slate-200">{meta?.title}</span>
          <span className="font-mono text-[11px] text-slate-500">{meta?.filename}</span>
        </div>
        <pre className="max-h-[68vh] overflow-auto p-5 font-mono text-xs leading-relaxed text-emerald-200/90">
          {content}
        </pre>
      </div>
    </div>
  );
}
