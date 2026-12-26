import { useEffect, useRef, useState } from 'react';

export interface MultiSelectOption<T extends string> {
  value: T;
  label: string;
}

interface MultiSelectFilterProps<T extends string> {
  label: string;
  options: readonly MultiSelectOption<T>[];
  selected: readonly T[];
  onChange: (selected: T[]) => void;
}

/**
 * Фильтр с множественным выбором (решение №23): отмеченные значения
 * объединяются по «ИЛИ», пустой выбор означает «Все». Панель закрывается
 * по клику вне её и клавишей Escape.
 */
export function MultiSelectFilter<T extends string>({
  label,
  options,
  selected,
  onChange,
}: MultiSelectFilterProps<T>) {
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) {
      return;
    }
    const handleMouseDown = (event: MouseEvent) => {
      if (
        rootRef.current &&
        event.target instanceof Node &&
        !rootRef.current.contains(event.target)
      ) {
        setOpen(false);
      }
    };
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleMouseDown);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleMouseDown);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [open]);

  const selectedOptions = options.filter((option) => selected.includes(option.value));
  const summary =
    selectedOptions.length === 0
      ? 'Все'
      : selectedOptions.length === 1
        ? selectedOptions[0].label
        : `${selectedOptions.length} выбрано`;
  const title =
    selectedOptions.length === 0
      ? `${label}: Все`
      : `${label}: ${selectedOptions.map((option) => option.label).join(', ')}`;

  const toggle = (value: T) => {
    onChange(
      selected.includes(value)
        ? selected.filter((item) => item !== value)
        : [...selected, value],
    );
  };

  return (
    <div className="filter-multiselect filter-select" ref={rootRef}>
      <button
        type="button"
        className={
          open
            ? 'field-input filter-multiselect-trigger filter-multiselect-trigger-open'
            : 'field-input filter-multiselect-trigger'
        }
        aria-haspopup="true"
        aria-expanded={open}
        title={title}
        onClick={() => setOpen((value) => !value)}
      >
        <span className="filter-multiselect-value">
          {label}: {summary}
        </span>
        <span className="filter-multiselect-caret" aria-hidden="true">
          ▾
        </span>
      </button>
      {open && (
        <div className="filter-multiselect-panel" role="group" aria-label={label}>
          {options.map((option) => (
            <label
              key={option.value}
              className="checkbox-field filter-multiselect-option"
            >
              <input
                type="checkbox"
                checked={selected.includes(option.value)}
                onChange={() => toggle(option.value)}
              />
              <span>{option.label}</span>
            </label>
          ))}
        </div>
      )}
    </div>
  );
}
