import React, { useEffect, useRef, useState } from 'react';
import { Check, ChevronDown, Globe } from 'lucide-react';
import type { AppLanguage, CountryFilter } from '../types';
import { getCountryLabel, t } from '../utils/i18n';

interface CountryOptionMeta {
  code: CountryFilter;
  gl: string;
  flag: string;
  hint: Record<AppLanguage, string>;
}

const COUNTRY_OPTIONS: CountryOptionMeta[] = [
  {
    code: 'BD',
    gl: 'BD',
    flag: '🇧🇩',
    hint: {
      en: 'Prioritize Bangladesh trending & search (gl=BD)',
      bn: 'বাংলাদেশের ট্রেন্ডিং ও সার্চ আগে দেখাবে (gl=BD)',
      hi: 'बांग्लादेश ट्रेंडिंग और सर्च प्राथमिकता (gl=BD)',
      ur: 'بنگلہ دیش ٹرینڈنگ اور سرچ کو ترجیح (gl=BD)',
    },
  },
  {
    code: 'IN',
    gl: 'IN',
    flag: '🇮🇳',
    hint: {
      en: 'Prioritize India trending & search (gl=IN)',
      bn: 'ভারতের ট্রেন্ডিং ও সার্চ আগে দেখাবে (gl=IN)',
      hi: 'भारत ट्रेंडिंग और सर्च प्राथमिकता (gl=IN)',
      ur: 'بھارت ٹرینڈنگ اور سرچ کو ترجیح (gl=IN)',
    },
  },
  {
    code: 'ALL',
    gl: 'US',
    flag: '🌍',
    hint: {
      en: 'Worldwide & international feeds (gl=US)',
      bn: 'বিশ্বব্যাপী ও আন্তর্জাতিক ফিড (gl=US)',
      hi: 'विश्वव्यापी और अंतर्राष्ट्रीय फ़ीड (gl=US)',
      ur: 'عالمی اور بین الاقوامی فیڈز (gl=US)',
    },
  },
];

export interface CountryRegionSelectorProps {
  value: CountryFilter;
  language: AppLanguage;
  onChange: (country: CountryFilter) => void;
  variant?: 'settings' | 'compact';
  disabled?: boolean;
}

export const CountryRegionSelector: React.FC<CountryRegionSelectorProps> = ({
  value,
  language,
  onChange,
  variant = 'settings',
  disabled = false,
}) => {
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement | null>(null);
  const active = COUNTRY_OPTIONS.find((opt) => opt.code === value) || COUNTRY_OPTIONS[0];
  const label = t(language, 'regionLabel');

  useEffect(() => {
    if (!open) return;
    const handleOutside = (e: MouseEvent) => {
      if (rootRef.current && !rootRef.current.contains(e.target as Node)) {
        setOpen(false);
      }
    };
    const handleKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false);
    };
    document.addEventListener('mousedown', handleOutside);
    document.addEventListener('keydown', handleKey);
    return () => {
      document.removeEventListener('mousedown', handleOutside);
      document.removeEventListener('keydown', handleKey);
    };
  }, [open]);

  const handleSelect = (code: CountryFilter) => {
    setOpen(false);
    if (code !== value) {
      onChange(code);
    }
  };

  return (
    <div
      ref={rootRef}
      className={`country-selector ${variant === 'compact' ? 'country-selector-compact' : 'country-selector-settings'}`}
    >
      <button
        type="button"
        className={`country-selector-trigger ${open ? 'open' : ''}`}
        disabled={disabled}
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-label={`${label}: ${getCountryLabel(active.code, language)}`}
        onClick={() => !disabled && setOpen((prev) => !prev)}
      >
        <span className="country-selector-leading">
          <Globe size={variant === 'compact' ? 14 : 16} className="country-selector-globe" />
          <span className="country-selector-text">
            {variant === 'settings' && (
              <span className="country-selector-caption">{label}</span>
            )}
            <span className="country-selector-value">
              <span>{active.flag}</span>
              <span>{getCountryLabel(active.code, language)}</span>
              <span className="country-gl-badge">gl={active.gl}</span>
            </span>
          </span>
        </span>
        <ChevronDown size={15} className={`country-selector-chevron ${open ? 'rotated' : ''}`} />
      </button>

      {open && (
        <div
          role="listbox"
          aria-label={label}
          className="country-selector-menu"
        >
          {COUNTRY_OPTIONS.map((opt) => {
            const selected = opt.code === active.code;
            return (
              <button
                key={opt.code}
                type="button"
                role="option"
                aria-selected={selected}
                className={`country-selector-option ${selected ? 'selected' : ''}`}
                onClick={() => handleSelect(opt.code)}
              >
                <span className="country-selector-option-flag">{opt.flag}</span>
                <span className="country-selector-option-body">
                  <span className="country-selector-option-title">
                    {getCountryLabel(opt.code, language)}
                    <span className="country-gl-badge">gl={opt.gl}</span>
                  </span>
                  <span className="country-selector-option-hint">
                    {opt.hint[language] || opt.hint.en}
                  </span>
                </span>
                {selected && <Check size={15} className="country-selector-check" />}
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
};
