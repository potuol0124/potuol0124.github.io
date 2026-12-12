// 토스 미니앱 빌드용 UI: 토스 디자인 시스템(TDS) 컴포넌트를 감싸요.
// plain.tsx 와 같은 이름·props 로 내보내야 해요 (parity.ts 가 확인해요).
import { Button, Chip, ChipItem, ListRow, SegmentedControl, Top } from '@toss/tds-mobile';
import type { ReactNode } from 'react';

export const uiName = 'tds';

export function Header({ title, subtitle }: { title: string; subtitle: string }) {
  return (
    <Top
      title={<Top.TitleParagraph>{title}</Top.TitleParagraph>}
      subtitleBottom={<Top.SubtitleParagraph>{subtitle}</Top.SubtitleParagraph>}
    />
  );
}

export interface ActionButtonProps {
  children: ReactNode;
  onClick: () => void;
  loading?: boolean;
  variant?: 'primary' | 'weak';
  size?: 'large' | 'medium';
  full?: boolean;
}

export function ActionButton({ children, onClick, loading, variant = 'primary', size = 'large', full }: ActionButtonProps) {
  return (
    <Button
      variant={variant === 'weak' ? 'weak' : 'fill'}
      size={size === 'large' ? 'xlarge' : 'medium'}
      display={full ? 'full' : 'inline'}
      loading={loading}
      onClick={onClick}
    >
      {children}
    </Button>
  );
}

export function ChipGroup({ children }: { children: ReactNode }) {
  return <Chip wrap>{children}</Chip>;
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
    <ChipItem selected={selected} onClick={onClick}>
      {children}
    </ChipItem>
  );
}

export interface SegmentedProps {
  value: string;
  onChange: (v: string) => void;
  options: { value: string; label: string }[];
  size?: 'small' | 'large';
}

export function Segmented({ value, onChange, options, size = 'large' }: SegmentedProps) {
  return (
    <SegmentedControl value={value} onChange={onChange} size={size} alignment="fixed">
      {options.map((o) => (
        <SegmentedControl.Item key={o.value} value={o.value} size={size}>
          <span className="nowrap">{o.label}</span>
        </SegmentedControl.Item>
      ))}
    </SegmentedControl>
  );
}

export interface ListItemProps {
  id?: string;
  highlighted?: boolean;
  left: ReactNode;
  title: string;
  subtitle: string;
  right?: ReactNode;
  onClick: () => void;
}

export function ListItem({ id, highlighted, left, title, subtitle, right, onClick }: ListItemProps) {
  return (
    <ListRow
      id={id}
      className={highlighted ? 'place-row highlighted' : 'place-row'}
      left={left}
      contents={<ListRow.Texts type="2RowTypeA" top={title} bottom={subtitle} />}
      right={right}
      arrowType="right"
      withTouchEffect
      onClick={onClick}
    />
  );
}
