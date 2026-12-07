export function BrandLogo({ className = 'w-7 h-7' }: { className?: string }) {
  return (
    <svg
      viewBox="0 0 36 36"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      className={className}
      aria-hidden="true"
    >
      <path
        d="M18 3L30 8.2V17.4C30 24.9 24.8 31.6 18 33.5C11.2 31.6 6 24.9 6 17.4V8.2L18 3Z"
        fill="#2563EB"
        fillOpacity="0.12"
        stroke="#2563EB"
        strokeWidth="1.75"
        strokeLinejoin="round"
      />
      <path
        d="M10.5 18H14.5L16.5 13L19.5 23L21.5 18H25.5"
        stroke="#2563EB"
        strokeWidth="2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
}
