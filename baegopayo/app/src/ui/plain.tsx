// 안드로이드 앱 빌드용 UI: TDS 없이 직접 만든 가벼운 컴포넌트예요.
// (TDS는 토스 미니앱 전용이라 독립 앱에는 넣지 않아요.) tds.tsx 와 같은 API 를 내보내요.
import type { ReactNode } from 'react';
import type { ActionButtonProps, ListItemProps, SegmentedProps } from './tds';
import './plain.css';

export const uiName = 'plain';

export function Header({ title, subtitle }: { title: string; subtitle: string }) {
  return (
    <header className="p-header">
      <h1>{title}</h1>
      <p>{subtitle}</p>
    </header>
  );
}

export function ActionButton({ children, onClick, loading, variant = 'primary', size = 'large', full }: ActionButtonProps) {
  return (
    <button
      type="button"
      className={`p-btn p-btn-${variant} p-btn-${size}${full ? ' p-btn-full' : ''}`}
      onClick={onClick}
      disabled={loading}
      aria-busy={loading}
    >
      {loading ? <span className="p-spinner" aria-label="불러오는 중" /> : children}
    </button>
  );
}

export function ChipGroup({ children }: { children: ReactNode }) {
  return <div className="p-chips">{children}</div>;
}

export function ChipToggle({
  selected,
  onClick,
  children,
}: {
  selected: boolean;
  onClick: () => void;
  children: string;
}) {
  return (
    <button type="button" className={`p-chip${selected ? ' selected' : ''}`} aria-pressed={selected} onClick={onClick}>
      {children}
    </button>
  );
}

export function Segmented({ value, onChange, options, size = 'large' }: SegmentedProps) {
  return (
    <div className={`p-seg p-seg-${size}`} role="radiogroup">
      {options.map((o) => (
        <button
          key={o.value}
          type="button"
          role="radio"
          aria-checked={o.value === value}
          className={o.value === value ? 'active' : ''}
          onClick={() => onChange(o.value)}
        >
          {o.label}
        </button>
      ))}
    </div>
  );
}

export function ListItem({ id, highlighted, left, title, subtitle, right, onClick }: ListItemProps) {
  return (
    <li id={id} className={`p-row${highlighted ? ' highlighted' : ''}`}>
      <button type="button" onClick={onClick}>
        <span className="p-row-left">{left}</span>
        <span className="p-row-texts">
          <span className="p-row-title">{title}</span>
          <span className="p-row-sub">{subtitle}</span>
        </span>
        {right && <span className="p-row-right">{right}</span>}
        <span className="p-row-arrow" aria-hidden>
          ›
        </span>
      </button>
    </li>
  );
}
