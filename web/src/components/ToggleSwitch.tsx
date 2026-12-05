import React from 'react';

export interface ToggleSwitchProps {
  checked: boolean;
  onChange: (nextChecked: boolean) => void;
  disabled?: boolean;
  label?: string;
  description?: string;
  ariaLabel?: string;
  compact?: boolean;
}

export const ToggleSwitch: React.FC<ToggleSwitchProps> = ({
  checked,
  onChange,
  disabled = false,
  label,
  description,
  ariaLabel,
  compact = false,
}) => {
  const handleToggle = () => {
    if (disabled) return;
    onChange(!checked);
  };

  if (!label) {
    return (
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        aria-label={ariaLabel || 'Toggle'}
        disabled={disabled}
        className={`toggle-switch ${compact ? 'compact' : ''} ${checked ? 'is-on' : ''}`}
        onClick={handleToggle}
      >
        <span className="toggle-track">
          <span className="toggle-thumb" />
        </span>
      </button>
    );
  }

  return (
    <div
      className={`toggle-row ${disabled ? 'is-disabled' : ''}`}
      onClick={handleToggle}
      role="presentation"
    >
      <div className="toggle-row-text">
        <span className="toggle-row-label">{label}</span>
        {description && <span className="card-meta toggle-row-desc">{description}</span>}
      </div>
      <button
        type="button"
        role="switch"
        aria-checked={checked}
        aria-label={ariaLabel || label}
        disabled={disabled}
        className={`toggle-switch ${compact ? 'compact' : ''} ${checked ? 'is-on' : ''}`}
        onClick={(e) => {
          e.stopPropagation();
          handleToggle();
        }}
      >
        <span className="toggle-track">
          <span className="toggle-thumb" />
        </span>
      </button>
    </div>
  );
};
