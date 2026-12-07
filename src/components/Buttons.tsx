import React from 'react';
import { Check, Loader2 } from 'lucide-react';

export type ButtonVariant = 'primary' | 'secondary' | 'glass' | 'danger';
export type ButtonStatus = 'default' | 'loading' | 'success' | 'error';

interface ActionButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  status?: ButtonStatus;
  children: React.ReactNode;
}

export function ActionButton({
  variant = 'primary',
  status = 'default',
  className = '',
  disabled,
  children,
  ...rest
}: ActionButtonProps) {
  const isDisabled = disabled || status === 'loading';

  const variantClasses: Record<ButtonVariant, string> = {
    primary:
      'bg-[#2563EB] hover:bg-[#1D4ED8] active:scale-[0.99] text-white shadow-xs border border-transparent',
    secondary:
      'bg-white dark:bg-[#151922] hover:bg-[#F7F8FA] dark:hover:bg-[#1E2430] text-[#17191D] dark:text-[#F1F5F9] border border-[rgba(20,30,50,0.09)] dark:border-white/10 active:scale-[0.99]',
    glass:
      'bg-white/75 dark:bg-[#1A202C]/75 backdrop-blur-md hover:bg-white/90 dark:hover:bg-[#1A202C]/90 text-[#17191D] dark:text-[#F1F5F9] border border-[rgba(20,30,50,0.08)] dark:border-white/12 shadow-xs active:scale-[0.99]',
    danger:
      'bg-[#DC5252]/12 hover:bg-[#DC5252]/20 text-[#DC5252] border border-[#DC5252]/20 active:scale-[0.99]',
  };

  const statusOverride =
    status === 'success'
      ? 'bg-[#16A36A] hover:bg-[#16A36A] text-white border-transparent'
      : status === 'error'
      ? 'bg-[#DC5252] hover:bg-[#DC5252] text-white border-transparent'
      : '';

  return (
    <button
      type={rest.type ?? 'button'}
      disabled={isDisabled}
      className={`inline-flex items-center justify-center gap-2 min-h-[40px] px-4 py-2 rounded-xl text-sm font-medium transition-all duration-150 whitespace-nowrap shrink-0 cursor-pointer disabled:opacity-45 disabled:cursor-not-allowed focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#2563EB] ${
        statusOverride || variantClasses[variant]
      } ${className}`}
      {...rest}
    >
      {status === 'loading' && <Loader2 className="w-4 h-4 animate-spin shrink-0" />}
      {status === 'success' && <Check className="w-4 h-4 shrink-0" />}
      {children}
    </button>
  );
}
