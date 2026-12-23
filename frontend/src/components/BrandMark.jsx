/**
 * Restrained architectural mark representing multi-node warehouse routing.
 */
export default function BrandMark({ className = 'h-7 w-7' }) {
  return (
    <svg
      viewBox="0 0 36 36"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      className={className}
      aria-hidden="true"
    >
      <rect x="2" y="2" width="32" height="32" rx="6" fill="#EDF2F6" stroke="#2C5270" strokeWidth="1.25" />
      <path d="M18 8L27 13V23L18 28L9 23V13L18 8Z" stroke="#2C5270" strokeWidth="1.4" strokeLinejoin="round" />
      <path d="M18 18V28M18 18L27 13M18 18L9 13" stroke="#2F6F6B" strokeWidth="1.2" strokeLinejoin="round" />
      <circle cx="18" cy="18" r="2.2" fill="#2C5270" />
    </svg>
  );
}
